"""Spring Boot의 예약 작업이 부르는 내부 주소."""

import asyncio

from fastapi import APIRouter, Depends, HTTPException, Response

from health_contents.sync import SyncResult, SyncUnavailable, sync_health_contents
from security import verify_service_token
from settings import Settings

router = APIRouter(prefix="/internal/health-contents")
_running = asyncio.Lock()


@router.post("/sync", dependencies=[Depends(verify_service_token)])
async def sync(response: Response) -> SyncResult:
    """401 토큰 다름, 503 설정 없음, 409 이미 도는 중."""
    # 쉬는 연결을 다시 쓰다 실패하지 않게 요청마다 닫는다(extraction/router.py와 같은 이유).
    response.headers["Connection"] = "close"
    if _running.locked():
        raise HTTPException(status_code=409, detail="이미 동기화하는 중입니다.")
    async with _running:
        try:
            return await sync_health_contents(Settings())
        except SyncUnavailable as error:
            raise HTTPException(status_code=503, detail=str(error)) from None
