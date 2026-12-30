"""결과지 PDF를 받아 읽은 결과를 돌려주는 내부 주소. Spring Boot만 부른다."""

import hmac
import os
import time
from datetime import datetime, timedelta, timezone
from typing import Annotated

from fastapi import APIRouter, Depends, Header, HTTPException, Request, Response
from fastapi.concurrency import run_in_threadpool

from extraction import ocr_engine
from extraction.parser import parse
from extraction.pdf_reader import PdfReadError, read_words
from extraction.photo_reader import clean, read_photo
from extraction.schemas import ExtractionResponse

MAX_PDF_BYTES = 10_485_760
PDF_SIGNATURE = b"%PDF-"
# 한국은 서머타임이 없어 고정값을 쓴다. Windows에는 시간대 자료가 없어 ZoneInfo를 쓸 수 없다.
SEOUL = timezone(timedelta(hours=9))

router = APIRouter(prefix="/internal")


def verify_service_token(
    x_service_token: Annotated[str | None, Header()] = None,
) -> None:
    """토큰 설정이 없으면 503, 헤더가 다르면 401."""
    expected = os.environ.get("AI_SERVICE_TOKEN", "")
    if not expected:
        raise HTTPException(status_code=503, detail="AI_SERVICE_TOKEN이 설정되지 않았습니다.")
    # 문자열끼리 비교하면 한글 등이 왔을 때 오류가 나므로 bytes로 비교한다.
    if not hmac.compare_digest((x_service_token or "").encode(), expected.encode()):
        raise HTTPException(status_code=401, detail="서비스 토큰이 올바르지 않습니다.")


@router.post("/extractions", dependencies=[Depends(verify_service_token)])
async def create_extraction(request: Request, response: Response) -> ExtractionResponse:
    """본문의 PDF를 읽는다. 읽지 못한 것도 200에 FAILED로 답한다."""
    # uvicorn은 쉬는 연결을 5초 뒤에 끊는데 Spring도 5초마다 부른다.
    # 끊기는 순간의 연결을 다시 쓰면 요청이 실패하므로 요청마다 연결을 닫는다.
    response.headers["Connection"] = "close"
    received_at = time.monotonic()
    pdf = await _read_body(request)
    # 읽는 동안에도 /health가 답할 수 있게 다른 스레드에서 돌린다.
    return await run_in_threadpool(_extract, pdf, received_at)


async def _read_body(request: Request) -> bytes:
    """본문을 메모리로만 받는다. 상한을 넘으면 나머지를 받지 않고 413으로 끝낸다."""
    body = bytearray()
    async for chunk in request.stream():
        if len(body) + len(chunk) > MAX_PDF_BYTES:
            raise HTTPException(status_code=413, detail="PDF는 10MB까지 받을 수 있습니다.")
        body += chunk
    return bytes(body)


def _extract(pdf: bytes, received_at: float) -> ExtractionResponse:
    if not pdf.startswith(PDF_SIGNATURE):
        return ExtractionResponse(status="FAILED", error_code="INVALID_PDF")
    rotations = None
    try:
        try:
            pages = read_words(pdf)
        except PdfReadError as error:
            # 글자가 없는 PDF(사진 결과지)만, OCR을 켠 곳에서 그림으로 읽는다.
            if error.code != "OCR_DISABLED" or not ocr_engine.is_enabled():
                raise
            pages, rotations = read_photo(pdf, received_at)
    except PdfReadError as error:
        return ExtractionResponse(status="FAILED", error_code=error.code)
    found = parse(pages, datetime.now(SEOUL).date())
    if rotations is not None:
        found = clean(found, pages)
    if not (found.name or found.examined_on or found.judgments or found.items):
        # 값을 못 읽어도 담당자가 바로 선 원본을 볼 수 있게 방향은 보낸다.
        return ExtractionResponse(
            status="FAILED", error_code="UNREADABLE", page_rotations=rotations
        )
    return ExtractionResponse(
        status="SUCCEEDED",
        name=found.name,
        examined_on=found.examined_on,
        judgments=found.judgments,
        overall_finding=found.overall_finding,
        items=found.items,
        page_rotations=rotations,
    )
