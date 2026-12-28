"""값을 찾는 규칙. PDF 없이 "단어와 위치" 목록으로 확인한다. 모든 값은 명백한 가짜다."""

from collections.abc import Callable
from datetime import date

from extraction.parser import Findings, Word, parse

TODAY = date(2026, 12, 28)


def _parse(*lines: str) -> Findings:
    """한 줄의 칸은 |로 나눈다. 칸 사이는 띄우고, 칸 안의 단어는 붙여 놓는다."""
    words = []
    for row, line in enumerate(lines):
        x = 0.0
        for cell in line.split("|"):
            for text in cell.split():
                words.append(Word(text, x, x + len(text) * 10, row * 20.0))
                x += len(text) * 10 + 3
            x += 60
    return parse([words], TODAY)


def _judgments(*lines: str) -> list[str]:
    return _parse(*lines, "◆ 안내").judgments


def test_reads_single_marked_judgment(
    record_property: Callable[[str, object], None],
) -> None:
    """판정 이름이 모두 인쇄돼 있어도 표시된 것 하나만 읽는다."""
    record_property("test_id", "UT-AI-HEALTH-006")

    assert _judgments(
        "판정 | □ 정상A | ■ 정상B(경계) | □ 일반 질환의심",
        "□ 고혈압ㆍ당뇨병 질환의심 | □ 유질환자",
    ) == ["NORMAL_B"]
    # 네모가 이름 뒤에 있는 모양
    assert _judgments("판정 | 정상A □ | 정상B □ | 유질환자 ☑") == ["UNDER_TREATMENT"]
    # 네모가 없으면 판정 이름이 정확히 하나일 때만 읽는다.
    assert _judgments("판정 | 일반 질환의심") == ["GENERAL_DISEASE_SUSPECTED"]
    # "◆" 뒤의 글은 판정으로 보지 않는다.
    assert _parse("판정 | 정상A", "◆ 안내", "유질환자 정상B").judgments == ["NORMAL_A"]


def test_reads_two_marked_judgments(
    record_property: Callable[[str, object], None],
) -> None:
    """표시가 두 개면 둘 다 읽는다."""
    record_property("test_id", "UT-AI-HEALTH-007")

    assert _judgments(
        "판정 | □ 정상A | □ 정상B | ■ 일반 질환의심",
        "✔ 고혈압·당뇨병·이상지질혈증 질환의심 | □ 유질환자",
    ) == [
        "GENERAL_DISEASE_SUSPECTED",
        "HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED",
    ]


def test_leaves_judgments_empty_when_unsure(
    record_property: Callable[[str, object], None],
) -> None:
    """표시를 확인할 수 없으면 빈 목록이다."""
    record_property("test_id", "UT-AI-HEALTH-008")

    # 네모 없이 이름만 모두 인쇄됨(표시가 그림이나 선)
    assert _judgments("판정 | 정상A | 정상B | 유질환자") == []
    # 네모가 하나도 표시되지 않음
    assert _judgments("판정 | □ 정상A | □ 정상B") == []
    # 네모가 줄 앞뒤 어디에도 없거나 양쪽에 있음
    assert _judgments("판정 | 정상A ■ 정상B □ 유질환자") == []
    assert _judgments("판정 | ■ 정상A □") == []
    # 일부 이름만 네모가 글자가 아님
    assert _judgments("판정 | ■ 정상A | □ 정상B", "유질환자") == []
    # 판정 범위의 끝("◆")을 알 수 없음
    assert _parse("판정 | ■ 정상A").judgments == []
    # "판정일"은 판정 줄이 아니다.
    assert _judgments("판정일 | 정상A") == []


def test_reads_exam_date_only(
    record_property: Callable[[str, object], None],
) -> None:
    """판정일은 검진일로 읽지 않고, 미래 날짜는 버린다."""
    record_property("test_id", "UT-AI-HEALTH-009")

    assert _parse("판정일 | 2026.12.01").examined_on is None
    assert _parse("검진일 | 2026-11-20 | 판정일 | 2026.12.01").examined_on == date(
        2026, 11, 20
    )
    assert _parse("검진일: 2026년 12월 28일").examined_on == TODAY
    assert _parse("검진일 | 2026.12.29").examined_on is None
    assert _parse("검진일 | 판정일 | 2026.12.01").examined_on is None
    assert _parse("검진일 | 2026.11.20", "검진일 | 2026.11.21").examined_on is None


def test_reads_values_and_drops_ambiguous_ones(
    record_property: Callable[[str, object], None],
) -> None:
    """참고치 앞의 숫자를 읽고, 후보가 둘 이상인 항목은 뺀다."""
    record_property("test_id", "UT-AI-HEALTH-010")

    items = _parse(
        "공복혈당(mg/dL) | 110 | 100미만",
        "HDL 콜레스테롤 | 55 | mg/dL | 60 이상",
        "총콜레스테롤 | 185 | 190",
        "키(cm) 및 몸무게(kg) | 170 | 65",
        "혈색소 | 14.2 | g/dL",
        "혈색소 | 15.0 | g/dL",
        "요단백 | 음성",
    ).items

    assert {
        i.item_code: (i.numeric_value or i.text_value, i.unit, i.reference_range)
        for i in items
    } == {
        "FBS": ("110", "mg/dL", "100미만"),
        "HDL": ("55", "mg/dL", "60 이상"),
        "URINE_PROTEIN": ("음성", None, None),
    }


def test_reads_name_without_mixing_doctor_name() -> None:
    """의사 성명은 수검자 이름으로 읽지 않는다."""
    assert _parse("성명 | 테스트직원일", "검진의사 성명 | 가짜의사").name == (
        "테스트직원일"
    )
    assert _parse("판정 의사 성명 | 가짜의사").name is None
    assert _parse("성명 | 생년월일 | 검진일").name is None


def _values(*lines: str) -> dict[str, str | None]:
    return {i.item_code: i.numeric_value for i in _parse(*lines).items}


def test_splits_paired_values_only_when_both_are_clear() -> None:
    """혈압과 키·몸무게가 한 칸에 묶이면 두 숫자가 모두 분명할 때만 나눠 읽는다."""
    assert _values(
        "혈압(최고/최저) | 120/80 | mmHg | 120/80 미만",
        "키(cm) 및 몸무게(kg) | 170.5/65",
    ) == {
        "HEIGHT": "170.5",
        "WEIGHT": "65",
        "SYSTOLIC_BP": "120",
        "DIASTOLIC_BP": "80",
    }
    assert _values("혈압 | 118 / 76 mmHg") == {
        "SYSTOLIC_BP": "118",
        "DIASTOLIC_BP": "76",
    }
    for unclear in (
        "혈압(최고/최저) | 120/ | mmHg",
        "혈압(최고/최저) | /80",
        "혈압(최저/최고) | 80/120",
        "혈압 | 80/120",
        "혈압 | 120/80 | 130/85",
        "혈압 | 120/80 미만",
        "고혈압 | 120/80",
        "키/몸무게 | 170/",
        "키(cm) 및 몸무게(kg) | 170 | 65",
        "몸무게/키 | 65/170",
    ):
        assert _values(unclear) == {}, unclear
    # 다른 줄의 값과 다르면 어느 것도 고르지 않는다.
    assert _values("혈압 | 120/80", "수축기 혈압 | 130") == {"DIASTOLIC_BP": "80"}
