"""사진 결과지 읽기. CI에는 OCR 도구가 없어 PaddleOCR 결과를 흉내 낸다. 모든 값은 명백한 가짜다."""

import io
import logging
import math
import time
from collections.abc import Callable
from datetime import date
from pathlib import Path
from types import SimpleNamespace

import pypdfium2 as pdfium
import pytest
from fastapi.testclient import TestClient

from extraction import ocr_engine, photo_reader
from extraction.parser import parse
from extraction.pdf_reader import PdfReadError
from main import app

URL = "/internal/extractions"
FIXTURES = Path(__file__).parent / "fixtures"
FAKE_TOKEN = "fake-service-token"
HEADERS = {"X-Service-Token": FAKE_TOKEN, "Content-Type": "application/pdf"}

client = TestClient(app)

# (글자, 왼쪽, 세로 가운데, 너비) 단위는 픽셀
SHEET = [
    ("일반건강검진 결과통보서", 100, 200, 600),
    ("수검자 성명", 100, 300, 240),
    ("테스트직원일", 400, 300, 260),
    ("검진일", 100, 380, 130),
    ("2026.11.20", 400, 380, 260),
    ("공복혈당", 100, 460, 200),
    ("110", 1800, 460, 80),
    ("총콜레스테롤", 100, 540, 260),
    ("185", 1800, 540, 80),
    ("판정", 100, 620, 90),
    ("■정상A", 400, 620, 180),
    ("◆ 안내", 100, 700, 150),
    ("생활습관 관리", 100, 780, 280),
    ("가짜 소견입니다", 400, 780, 320),
]


class FakeEngine:
    """predict를 부를 때마다 정해 둔 글자와 위치를 돌려준다."""

    def __init__(self, boxes, angle=0, tilt=0.0, heights=(40,), on_predict=None, scores=None):
        self.scores = [(scores or {}).get(box[0], 0.99) for box in boxes]
        self.calls = 0
        self.angle = angle
        self.on_predict = on_predict
        cos, sin = math.cos(math.radians(tilt)), math.sin(math.radians(tilt))
        self.texts, self.polys = [], []
        for index, (text, x, center, width) in enumerate(boxes):
            half = heights[index % len(heights)] / 2
            corners = [(x, center - half), (x + width, center - half),
                       (x + width, center + half), (x, center + half)]
            self.texts.append(text)
            self.polys.append([(cx * cos - cy * sin, cx * sin + cy * cos) for cx, cy in corners])

    def predict(self, image):
        self.calls += 1
        if self.on_predict:
            self.on_predict()
        return [
            {
                "rec_texts": self.texts,
                "rec_scores": self.scores,
                "rec_polys": self.polys,
                "doc_preprocessor_res": {"angle": self.angle},
            }
        ]


@pytest.fixture(autouse=True)
def settings(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.setenv("AI_SERVICE_TOKEN", FAKE_TOKEN)
    monkeypatch.setenv("OCR_ENABLED", "true")
    # 그림으로 바꾸려면 numpy가 필요하다. 가짜 엔진은 그림을 보지 않는다.
    monkeypatch.setattr(photo_reader, "_render", lambda page, scale: None)


def _use(monkeypatch: pytest.MonkeyPatch, engine: FakeEngine) -> FakeEngine:
    monkeypatch.setattr(ocr_engine, "get_engine", lambda: engine)
    return engine


def _extract(filename: str = "sample_image_only.pdf") -> dict:
    pdf = (FIXTURES / filename).read_bytes()
    response = client.post(URL, content=pdf, headers=HEADERS)
    assert response.status_code == 200
    return response.json()


def _values(body: dict) -> dict:
    return {item["itemCode"]: item["numericValue"] for item in body["items"]}


def _blank_pdf(pages: int) -> bytes:
    document = pdfium.PdfDocument.new()
    for _ in range(pages):
        document.new_page(595, 842)
    buffer = io.BytesIO()
    document.save(buffer)
    document.close()
    return buffer.getvalue()


def test_runs_ocr_only_for_photos_when_enabled(
    monkeypatch: pytest.MonkeyPatch,
    record_property: Callable[[str, object], None],
) -> None:
    """꺼져 있으면 OCR_DISABLED이고, 글자가 있는 PDF는 켜져 있어도 OCR을 부르지 않는다."""
    record_property("test_id", "UT-AI-HEALTH-013")
    engine = _use(monkeypatch, FakeEngine(SHEET))

    text_pdf = _extract("sample_ok.pdf")
    monkeypatch.setenv("OCR_ENABLED", "")
    photo_pdf = _extract()

    assert (text_pdf["status"], text_pdf["pageRotations"]) == ("SUCCEEDED", None)
    assert (photo_pdf["errorCode"], photo_pdf["pageRotations"]) == ("OCR_DISABLED", None)
    assert engine.calls == 0


def test_reads_photo_without_judgments_and_finding(
    monkeypatch: pytest.MonkeyPatch,
    record_property: Callable[[str, object], None],
) -> None:
    """이름·검진일·수치를 읽고, parser가 찾은 판정과 종합 소견은 비운다."""
    record_property("test_id", "UT-AI-HEALTH-014")
    _use(monkeypatch, FakeEngine(SHEET))
    pdf = (FIXTURES / "sample_image_only.pdf").read_bytes()
    pages, _ = photo_reader.read_photo(pdf, time.monotonic())
    parsed = parse(pages, date(2026, 12, 29))
    assert parsed.judgments and parsed.overall_finding

    body = _extract()

    assert body["status"] == "SUCCEEDED"
    assert (body["name"], body["examinedOn"]) == ("테스트직원일", "2026-11-20")
    assert _values(body) == {"FBS": "110", "TOTAL_CHOLESTEROL": "185"}
    assert (body["judgments"], body["overallFinding"]) == ([], None)
    assert body["pageRotations"] == [0]


@pytest.mark.parametrize(("printed", "score"), [("cm", 0.69), ("Cm", 0.69), ("m", 0.98)])
def test_keeps_height_unit(
    monkeypatch: pytest.MonkeyPatch,
    record_property: Callable[[str, object], None],
    printed: str,
    score: float,
) -> None:
    """cm를 낮은 점수로 읽거나 m로 잘못 읽어도 키의 단위를 남기고, 점수가 낮은 값은 받지 않는다."""
    record_property("test_id", "UT-AI-HEALTH-036")
    boxes = [
        ("키", 100, 200, 50), ("170", 600, 200, 80), (printed, 900, 200, 60),
        ("몸무게", 100, 280, 150), ("65", 600, 280, 60), ("kg", 900, 280, 60),
        ("공복혈당", 100, 360, 200), ("110", 600, 360, 80),
    ]
    _use(monkeypatch, FakeEngine(boxes, scores={printed: score, "110": 0.69}))

    items = {i["itemCode"]: (i["numericValue"], i["unit"]) for i in _extract()["items"]}

    assert items["HEIGHT"] == ("170", "cm")
    assert items["WEIGHT"] == ("65", "kg")
    assert "FBS" not in items


@pytest.mark.parametrize("printed", ["m", "Cm"])
def test_keeps_height_unit_above_its_number(
    monkeypatch: pytest.MonkeyPatch,
    record_property: Callable[[str, object], None],
    printed: str,
) -> None:
    """단위가 숫자보다 조금 위에 찍혀도 왼쪽부터 보고 cm로 맞춘다."""
    record_property("test_id", "UT-AI-HEALTH-036")
    boxes = [("키", 100, 200, 50), ("170", 600, 200, 80), (printed, 900, 198, 40)]
    _use(monkeypatch, FakeEngine(boxes))

    items = [(i["itemCode"], i["numericValue"], i["unit"]) for i in _extract()["items"]]

    assert items == [("HEIGHT", "170", "cm")]


@pytest.mark.parametrize(
    ("tilt", "heights"), [(3.0, (40,)), (-3.0, (40,)), (0.0, (30, 60, 44))]
)
def test_keeps_values_on_the_same_line(
    monkeypatch: pytest.MonkeyPatch,
    record_property: Callable[[str, object], None],
    tilt: float,
    heights: tuple[int, ...],
) -> None:
    """3도 기울었거나 상자 높이가 제각각이어도 같은 줄의 숫자를 고른다."""
    record_property("test_id", "UT-AI-HEALTH-037")
    _use(monkeypatch, FakeEngine(SHEET, tilt=tilt, heights=heights))

    assert _values(_extract()) == {"FBS": "110", "TOTAL_CHOLESTEROL": "185"}


def test_drops_implausible_values(
    monkeypatch: pytest.MonkeyPatch,
    record_property: Callable[[str, object], None],
) -> None:
    """범위를 벗어나거나 있어야 할 소수점이 없는 수치를 뺀다."""
    record_property("test_id", "UT-AI-HEALTH-038")
    rows = [("키", "170"), ("몸무게", "655"), ("체질량지수", "22"), ("혈색소", "135"),
            ("혈청 크레아티닌", "9"), ("공복혈당", "110"), ("신사구체여과율", "0"), ("AST", "25")]
    boxes = [
        box
        for index, (label, value) in enumerate(rows)
        for box in ((label, 100, 200 + index * 80, 300), (value, 600, 200 + index * 80, 80))
    ]
    _use(monkeypatch, FakeEngine(boxes))

    assert _values(_extract()) == {"HEIGHT": "170", "FBS": "110", "AST": "25"}


@pytest.mark.parametrize(
    ("rows", "unclear"),
    [
        ([("공복혈당", "110", "95")], ["110"]),
        ([("공복혈당", "126", "100", "미만")], ["126", "미만"]),
        ([("공복혈당", "-", "95")], ["-"]),
        ([("공복혈당", "", "95")], [""]),
        ([("공복혈당", "110"), ("공복혈당", "95")], ["110"]),
        ([("혈압", "128/84", "118/76")], ["128/84"]),
        ([("혈압", "128/84"), ("혈압", "118/76")], ["128/84"]),
        ([("키/몸무게", "170/65"), ("키/몸무게", "171/66")], ["170/65"]),
        ([("요단백", "양성", "음성")], ["양성"]),
    ],
)
def test_drops_item_with_unclear_value(
    monkeypatch: pytest.MonkeyPatch,
    record_property: Callable[[str, object], None],
    rows: list[tuple[str, ...]],
    unclear: list[str],
) -> None:
    """흐린 값이 있는 항목은 옆 칸이나 다른 줄의 값(지난 결과, 참고치)으로 채우지 않고 뺀다."""
    record_property("test_id", "UT-AI-HEALTH-038")
    boxes = [
        (text, 100 + column * 400, 200 + index * 80, 200)
        for index, row in enumerate([*rows, ("AST", "25")])
        for column, text in enumerate(row)
    ]
    _use(monkeypatch, FakeEngine(boxes, scores=dict.fromkeys(unclear, 0.75)))

    assert _values(_extract()) == {"AST": "25"}


@pytest.mark.parametrize(("angle", "expected"), [(0, 0), (90, 270), (180, 180), (270, 90)])
def test_converts_angle_to_clockwise_rotation(
    monkeypatch: pytest.MonkeyPatch,
    record_property: Callable[[str, object], None],
    angle: int,
    expected: int,
) -> None:
    """angle을 시계 방향 값으로 바꾸고, 가로로 선 한글 줄이 8개보다 적으면 0이다."""
    record_property("test_id", "UT-AI-HEALTH-012")
    lines = [("가짜 결과지", 100, 200 + index * 80, 300) for index in range(8)]

    _use(monkeypatch, FakeEngine(lines, angle=angle))
    assert _extract()["pageRotations"] == [expected]

    _use(monkeypatch, FakeEngine(lines[:7], angle=angle))
    body = _extract()
    assert (body["errorCode"], body["pageRotations"]) == ("UNREADABLE", [0])

    # 옆으로 누운 세로 상자는 글자가 읽혀도 세지 않는다.
    sideways = [("가짜 결과지", 100 + index * 80, 200 + index * 400, 40) for index in range(10)]
    _use(monkeypatch, FakeEngine(sideways, angle=angle, heights=(300,)))
    assert _extract()["pageRotations"] == [0]


def test_reports_failure_without_logging_contents(
    monkeypatch: pytest.MonkeyPatch,
    record_property: Callable[[str, object], None],
    caplog: pytest.LogCaptureFixture,
) -> None:
    """읽는 중 오류가 나면 OCR_FAILED이고, 로그에 읽은 글자가 없다."""
    record_property("test_id", "UT-AI-HEALTH-039")
    caplog.set_level(logging.DEBUG)

    def fail():
        raise ValueError("테스트직원일 공복혈당")

    _use(monkeypatch, FakeEngine(SHEET, on_predict=fail))

    body = _extract()

    assert (body["status"], body["errorCode"]) == ("FAILED", "OCR_FAILED")
    assert "ValueError" in caplog.text
    for secret in ("테스트직원일", "공복혈당"):
        assert secret not in caplog.text


def test_stops_after_time_limit(
    monkeypatch: pytest.MonkeyPatch,
    record_property: Callable[[str, object], None],
) -> None:
    """240초가 지나면 다음 쪽을 시작하지 않고 그때까지 읽은 값을 준다. 한 쪽도 못 읽으면 실패다."""
    record_property("test_id", "UT-AI-HEALTH-040")
    clock = [0.0]
    monkeypatch.setattr(photo_reader, "time", SimpleNamespace(monotonic=lambda: clock[0]))

    def take_200_seconds():
        clock[0] += 200

    engine = _use(monkeypatch, FakeEngine(SHEET, angle=90, on_predict=take_200_seconds))
    pdf = _blank_pdf(3)

    pages, rotations = photo_reader.read_photo(pdf, 0.0)

    assert engine.calls == 2
    assert pages[0] and pages[1] and pages[2] == []
    assert rotations[2] == 0
    with pytest.raises(PdfReadError) as error:
        photo_reader.read_photo(pdf, 0.0)
    assert error.value.code == "OCR_FAILED"
    assert engine.calls == 2
