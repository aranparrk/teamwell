"""AI 서비스 설정. 값은 환경변수에서만 읽는다(COM-08). 비밀값은 SecretStr이라 출력해도 가려진다."""

from pydantic import SecretStr
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    # .env에는 다른 서비스의 값도 있으므로 모르는 값은 무시한다.
    model_config = SettingsConfigDict(extra="ignore")

    ai_service_token: SecretStr = SecretStr("")
    # stub(연습) 또는 atlas. 비어 있으면 외부 서비스를 부르는 기능은 503이다.
    rag_engine: str = ""
    openai_api_key: SecretStr = SecretStr("")
    openai_embedding_model: str = "text-embedding-3-small"
    mongodb_uri: SecretStr = SecretStr("")
    kdca_api_token: SecretStr = SecretStr("")
