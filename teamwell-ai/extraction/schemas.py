"""결과지 읽기 응답 모델. JSON 이름은 camelCase, Python 안에서는 snake_case로 쓴다."""

from datetime import date
from typing import Literal

from pydantic import BaseModel, ConfigDict
from pydantic.alias_generators import to_camel

JudgmentCode = Literal[
    "NORMAL_A",
    "NORMAL_B",
    "GENERAL_DISEASE_SUSPECTED",
    "HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED",
    "UNDER_TREATMENT",
]

ErrorCode = Literal[
    "INVALID_PDF",
    "ENCRYPTED_PDF",
    "OCR_DISABLED",
    "UNREADABLE",
    "OCR_FAILED",
]


class CamelModel(BaseModel):
    # 검증 오류 메시지에 결과지에서 읽은 값이 섞여 로그에 남지 않게 입력값을 숨긴다.
    model_config = ConfigDict(
        alias_generator=to_camel,
        validate_by_name=True,
        validate_by_alias=True,
        hide_input_in_errors=True,
    )


class ExtractionItem(CamelModel):
    """검사 항목 한 줄. 수치는 소수 오차를 막으려고 문자열로 보낸다."""

    item_code: str
    item_name: str
    numeric_value: str | None = None
    text_value: str | None = None
    unit: str | None = None
    reference_range: str | None = None


class ExtractionResponse(CamelModel):
    """결과지 한 장을 읽은 결과. 읽지 못했으면 status가 FAILED이고 error_code에 이유가 있다."""

    status: Literal["SUCCEEDED", "FAILED"]
    error_code: ErrorCode | None = None
    name: str | None = None
    examined_on: date | None = None
    judgments: list[JudgmentCode] = []
    overall_finding: str | None = None
    items: list[ExtractionItem] = []
    # 쪽마다 시계 방향으로 더 돌릴 각도. 사진을 읽지 않았으면 None
    page_rotations: list[int] | None = None
