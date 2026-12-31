"""Spring Boot만 부르는 내부 주소의 토큰 확인."""

import hmac
from typing import Annotated

from fastapi import Header, HTTPException

from settings import Settings


def verify_service_token(
    x_service_token: Annotated[str | None, Header()] = None,
) -> None:
    """토큰 설정이 없으면 503, 헤더가 다르면 401."""
    expected = Settings().ai_service_token.get_secret_value()
    if not expected:
        raise HTTPException(status_code=503, detail="AI_SERVICE_TOKEN이 설정되지 않았습니다.")
    # 문자열끼리 비교하면 한글 등이 왔을 때 오류가 나므로 bytes로 비교한다.
    if not hmac.compare_digest((x_service_token or "").encode(), expected.encode()):
        raise HTTPException(status_code=401, detail="서비스 토큰이 올바르지 않습니다.")
