"""결과지에서 읽는 검사 항목표. 우울증·조기정신증·간염처럼 민감한 값은 읽지 않는다."""

from typing import NamedTuple


class ItemSpec(NamedTuple):
    code: str
    name: str
    # 결과지에 적히는 이름. 띄어쓰기와 대소문자는 무시하고 비교한다.
    aliases: tuple[str, ...]
    is_text: bool = False


ITEMS = (
    ItemSpec("HEIGHT", "키", ("키", "신장")),
    ItemSpec("WEIGHT", "몸무게", ("몸무게", "체중")),
    ItemSpec("BMI", "체질량지수", ("체질량지수", "BMI")),
    ItemSpec("WAIST", "허리둘레", ("허리둘레",)),
    ItemSpec("SYSTOLIC_BP", "수축기 혈압", ("수축기 혈압", "혈압(수축기)")),
    ItemSpec("DIASTOLIC_BP", "이완기 혈압", ("이완기 혈압", "혈압(이완기)")),
    ItemSpec("HEMOGLOBIN", "혈색소", ("혈색소",)),
    ItemSpec("FBS", "공복혈당", ("공복혈당", "식전혈당")),
    ItemSpec("TOTAL_CHOLESTEROL", "총콜레스테롤", ("총콜레스테롤",)),
    ItemSpec("HDL", "HDL 콜레스테롤", ("HDL 콜레스테롤", "HDL-콜레스테롤")),
    ItemSpec("TRIGLYCERIDE", "중성지방", ("중성지방", "트리글리세라이드")),
    ItemSpec("LDL", "LDL 콜레스테롤", ("LDL 콜레스테롤", "LDL-콜레스테롤")),
    ItemSpec("CREATININE", "혈청 크레아티닌", ("혈청 크레아티닌", "혈청크레아티닌")),
    ItemSpec("EGFR", "신사구체여과율", ("신사구체여과율", "e-GFR", "eGFR")),
    ItemSpec("AST", "AST", ("AST",)),
    ItemSpec("ALT", "ALT", ("ALT",)),
    ItemSpec("GGT", "감마지티피", ("감마지티피", "감마GTP", "r-GTP", "GGT")),
    ItemSpec("URINE_PROTEIN", "요단백", ("요단백",), is_text=True),
)
