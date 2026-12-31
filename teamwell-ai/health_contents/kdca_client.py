"""질병관리청 국가건강정보포털에서 콘텐츠 하나를 받아 읽는다.

토큰이 요청 주소에 들어가므로 주소와 httpx2의 오류 메시지를 로그나 예외에 싣지 않는다.
"""

import logging
import ssl
import xml.etree.ElementTree as ElementTree
from dataclasses import dataclass

import httpx2

from health_contents.errors import ContentError

# http로 부르면 301로 https에 넘긴다. 토큰이 주소에 있으므로 처음부터 https로 부른다.
URL = "https://api.kdca.go.kr/api/provide/healthInfo"
TIMEOUT_SECONDS = 10.0
MAX_BYTES = 5 * 1024 * 1024
ATTEMPTS = 2

# 두 패키지는 낮은 수준의 로그에 요청 주소(토큰 포함)를 남긴다.
for _name in ("httpx2", "httpcore2"):
    logging.getLogger(_name).setLevel(logging.WARNING)


@dataclass
class Content:
    content_id: str
    title: str
    sections: list[tuple[str, str]]  # (소제목, 본문)


def create_client() -> httpx2.AsyncClient:
    """질병관리청 요청에만 쓰는 클라이언트를 만든다.

    질병관리청 서버는 안전한 재협상(RFC 5746)을 지원하지 않아 기본 설정으로는 연결되지 않는다.
    그 확인만 풀고 인증서와 주소 확인은 그대로 한다. 다른 서버에는 쓰지 않는다.
    """
    context = ssl.create_default_context()
    context.options |= ssl.OP_LEGACY_SERVER_CONNECT
    return httpx2.AsyncClient(verify=context)


async def fetch(client: httpx2.AsyncClient, content_id: str, token: str) -> Content:
    """연결 실패, 시간 초과, 5xx만 한 번 더 시도한다.

    Raises:
        ContentError: KDCA_UNAVAILABLE, KDCA_REJECTED, PARSE_FAILED
    """
    for attempt in range(1, ATTEMPTS + 1):
        try:
            return parse(await _download(client, content_id, token), content_id)
        except httpx2.HTTPError:
            if attempt == ATTEMPTS:
                break
        except ContentError as error:
            if error.reason != "KDCA_UNAVAILABLE" or attempt == ATTEMPTS:
                raise
    # 원래 오류에는 주소가 들어 있어 이어 붙이지 않는다.
    raise ContentError("KDCA_UNAVAILABLE")


async def _download(client: httpx2.AsyncClient, content_id: str, token: str) -> bytes:
    body = bytearray()
    async with client.stream(
        "GET", URL, params={"TOKEN": token, "cntntsSn": content_id}, timeout=TIMEOUT_SECONDS
    ) as response:
        if response.status_code >= 500:
            raise ContentError("KDCA_UNAVAILABLE")
        # 질병관리청은 성공해도 201로 답한다. 내용의 성공 여부는 CODE로 본다.
        if not response.is_success:
            raise ContentError("KDCA_REJECTED")
        async for chunk in response.aiter_bytes():
            body += chunk
            if len(body) > MAX_BYTES:
                raise ContentError("PARSE_FAILED")
    return bytes(body)


def parse(xml: bytes, content_id: str) -> Content:
    """응답 XML에서 제목과 소제목별 본문을 꺼낸다."""
    # DTD는 정상 응답에 없고, 있으면 엔티티를 부풀리는 공격일 수 있다.
    if b"<!DOCTYPE" in xml.upper():
        raise ContentError("PARSE_FAILED")
    try:
        root = ElementTree.fromstring(xml)
    except (ElementTree.ParseError, ValueError, LookupError):
        # 지원하지 않는 문자 인코딩은 ParseError가 아닌 오류로 온다.
        raise ContentError("PARSE_FAILED") from None

    if _first(root, "CODE") != "S001":
        raise ContentError("KDCA_REJECTED")
    title = _first(root, "CNTNTSSJ")
    if not title or _first(root, "CNTNTS_SN") != content_id:
        raise ContentError("PARSE_FAILED")
    sections = [
        (_first(section, "CNTNTS_CL_NM"), _first(section, "CNTNTS_CL_CN"))
        for section in root.iter("cntntsCl")
    ]
    return Content(content_id, title, sections)


def _first(element: ElementTree.Element, tag: str) -> str:
    found = next(element.iter(tag), None)
    if found is None:
        return ""
    # CDATA가 아닌 태그가 섞이면 .text는 앞부분만 준다. 잘린 글을 저장하지 않는다.
    if len(found):
        raise ContentError("PARSE_FAILED")
    return (found.text or "").strip()
