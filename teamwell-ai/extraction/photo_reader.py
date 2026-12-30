"""사진 결과지(글자가 없는 PDF)를 쪽마다 그림으로 바꿔 읽는다.

결과는 parser가 쓰는 "단어와 위치"다. 그림과 읽은 글자는 메모리에서만 다루고 로그에 남기지 않는다.
"""

import logging
import math
import re
import time
from dataclasses import dataclass, replace
from statistics import median

import pypdfium2 as pdfium

from extraction import ocr_engine
from extraction.items import ITEMS
from extraction.parser import UNITS, Findings, Word, _after_label, _is_item_tail
from extraction.parser import _to_lines as _to_text_lines
from extraction.pdf_reader import PdfReadError

log = logging.getLogger(__name__)

# 이 점수보다 낮게 읽은 글자는 쓰지 않는다. 단위는 정해진 글자와 같아야만 받으므로 더 낮은 점수도 받는다.
MIN_SCORE = 0.8
MIN_UNIT_SCORE = 0.5
NUMBER_PATTERN = re.compile(r"\d+(\.\d+)?")
# 점수가 낮은 값이 있던 자리. 그냥 버리면 옆의 지난 결과나 참고치를 이번 값으로 읽는다.
UNCLEAR = "\ufffd"
# 값일 수 있는 글자: 숫자(kg/m2 같은 단위 속 숫자는 뺌), 요단백 결과, "-"처럼 글자가 없는 것(못 읽은 빈 칸 포함)
VALUE_PATTERN = re.compile(r"(?<![A-Za-z/.\d])\d|음성|양성|^[^A-Za-z가-힣]*$")
# "키/몸무게"처럼 두 항목을 묶어 적은 칸을 나누는 글자
PAIR_SEPARATOR = re.compile(r"[/,·ㆍ]")
# 그림의 긴 변 길이(픽셀)
RENDER_LONG_SIDE = 2500
# 요청을 받고 이 시간이 지나면 다음 쪽을 시작하지 않는다. Spring이 먼저 포기하면 읽은 것이 모두 버려진다.
TIME_LIMIT_SECONDS = 240
# 기울기를 잴 만큼 가로로 긴 글자 상자의 너비/높이와, 필요한 상자 수
SKEW_BOX_RATIO = 5
SKEW_MIN_BOXES = 3
# 세운 뒤 한글이 2자 이상 든 줄이 이만큼 읽혀야 방향을 믿는다. 거꾸로 선 글자는 점수가 낮아 거의 남지 않는다.
MIN_HANGUL_LINES = 8
HANGUL_PATTERN = re.compile("[가-힣]")

# 소수점이 빠진 숫자(13.5 → 135)를 거르는 범위다. 정상·이상을 판단하는 기준이 아니다.
ACCEPTED_RANGES = {
    "HEIGHT": (100, 230),
    "WEIGHT": (20, 250),
    "BMI": (10, 80),
    "WAIST": (40, 200),
    "SYSTOLIC_BP": (60, 260),
    "DIASTOLIC_BP": (30, 160),
    "HEMOGLOBIN": (3, 25),
    "FBS": (30, 800),
    "TOTAL_CHOLESTEROL": (50, 800),
    "HDL": (5, 200),
    "TRIGLYCERIDE": (10, 5000),
    "LDL": (5, 600),
    "CREATININE": (0.1, 20),
    "EGFR": (1, 200),
    "AST": (1, 5000),
    "ALT": (1, 5000),
    "GGT": (1, 5000),
}
# 0.9가 9로 읽혀도 범위 안이라, 이 항목은 소수점이 없으면 뺀다.
DECIMAL_REQUIRED = {"BMI", "HEMOGLOBIN", "CREATININE"}


@dataclass(frozen=True)
class _Box:
    """읽은 글자 덩어리 하나. 위치는 픽셀이고 기울기를 맞춘 뒤의 값이다."""

    text: str
    x0: float
    x1: float
    center: float
    height: float


def read_photo(pdf: bytes, received_at: float) -> tuple[list[list[Word]], list[int]]:
    """쪽별 단어 목록과, 쪽마다 시계 방향으로 더 돌릴 각도를 돌려준다.

    received_at은 요청을 받은 time.monotonic() 값이다. 시간이 지나 읽지 못한 쪽은 단어가 없고 각도가 0이다.
    PdfReadError: OCR_FAILED(읽는 중 오류, 한 쪽도 읽지 못함)
    """
    try:
        with ocr_engine.LOCK:
            return _read_pages(pdf, received_at + TIME_LIMIT_SECONDS)
    except PdfReadError:
        raise
    except Exception as error:
        # 원래 예외에는 읽은 내용이 섞일 수 있어 종류만 남긴다.
        log.warning("사진 결과지를 읽지 못했습니다. 종류: %s", type(error).__name__)
        raise PdfReadError("OCR_FAILED") from None


def clean(found: Findings, pages: list[list[Word]]) -> Findings:
    """사진에서 믿기 어려운 값을 비운다. pages는 read_photo가 준 단어 목록이다.

    네모 표시는 믿을 수 없고, 긴 글은 한두 글자만 틀려도 뜻이 바뀌어 판정과 종합 소견은 비운다.
    """
    unclear = _unclear_items(pages)
    items = [
        item
        for item in found.items
        if item.item_code not in unclear and _is_plausible(item.item_code, item.numeric_value)
    ]
    return replace(found, judgments=[], overall_finding=None, items=items)


def _unclear_items(pages: list[list[Word]]) -> set[str]:
    """이름 오른쪽에 흐린 값이 있는 항목. 다른 줄에서 읽은 값도 지난 결과일 수 있어 항목째 뺀다."""
    codes = set()
    for line in (line for words in pages for line in _to_text_lines(words)):
        if UNCLEAR not in line:
            continue
        texts = [part for text in line for part in PAIR_SEPARATOR.split(text) if part]
        for spec in ITEMS:
            aliases = spec.aliases
            if spec.code in ("SYSTOLIC_BP", "DIASTOLIC_BP"):
                aliases += ("혈압",)
            for alias in aliases:
                if any(
                    UNCLEAR in rest and _is_item_tail(texts, alias, rest[0])
                    for _, rest in _after_label(texts, alias)
                ):
                    codes.add(spec.code)
    return codes


def _is_plausible(code: str, value: str | None) -> bool:
    if value is None:
        return True
    if code in DECIMAL_REQUIRED and "." not in value:
        return False
    low, high = ACCEPTED_RANGES[code]
    return low <= float(value) <= high


def _read_pages(pdf: bytes, deadline: float) -> tuple[list[list[Word]], list[int]]:
    document = pdfium.PdfDocument(pdf)
    try:
        pages: list[list[Word]] = [[] for _ in range(len(document))]
        rotations = [0] * len(document)
        for index in range(len(document)):
            if time.monotonic() >= deadline:
                if index == 0:
                    raise PdfReadError("OCR_FAILED")
                break
            page = document[index]
            scale = RENDER_LONG_SIDE / max(page.get_size())
            image = _render(page, scale)
            result = ocr_engine.get_engine().predict(image)[0]
            del image
            page.close()
            lines = _to_lines(_to_boxes(*_reliable(result)))
            pages[index] = _to_words(lines, scale)
            rotations[index] = _rotation(result["doc_preprocessor_res"]["angle"], lines)
        return pages, rotations
    finally:
        document.close()


def _render(page: pdfium.PdfPage, scale: float):
    # 기본 색 순서(BGR)가 PaddleOCR이 받는 순서와 같다.
    return page.render(scale=scale).to_numpy()


def _reliable(result: dict) -> tuple[list[str], list]:
    """믿을 만한 점수의 글자와 단위만 남긴다. 점수가 낮은 값은 자리만 UNCLEAR로 남긴다."""
    kept = []
    for text, score, poly in zip(result["rec_texts"], result["rec_scores"], result["rec_polys"]):
        is_unit = text.strip("()").lower() in UNITS
        if score >= (MIN_UNIT_SCORE if is_unit else MIN_SCORE):
            kept.append((text, poly))
        elif VALUE_PATTERN.search(text):
            kept.append((UNCLEAR, poly))
    return [text for text, _ in kept], [poly for _, poly in kept]


def _to_boxes(texts: list[str], polys: list) -> list[_Box]:
    """네 꼭짓점(왼쪽 위부터 시계 방향)을 기울기를 되돌린 상자로 바꾼다.

    PaddleOCR은 90도 단위만 세운다. 조금만 기울어도 표의 왼쪽과 오른쪽 높이가 어긋나 옆줄 숫자를 읽게 된다.
    """
    quads = [[(float(x), float(y)) for x, y in poly] for poly in polys]
    slopes = [
        math.atan2(q[1][1] - q[0][1], q[1][0] - q[0][0])
        for q in quads
        if math.dist(q[0], q[1]) >= SKEW_BOX_RATIO * math.dist(q[0], q[3])
    ]
    skew = median(slopes) if len(slopes) >= SKEW_MIN_BOXES else 0.0
    cos, sin = math.cos(skew), math.sin(skew)
    boxes = []
    for text, quad in zip(texts, quads):
        xs = [x * cos + y * sin for x, y in quad]
        ys = [y * cos - x * sin for x, y in quad]
        boxes.append(
            _Box(text, min(xs), max(xs), sum(ys) / 4, math.dist(quad[0], quad[3]))
        )
    return boxes


def _to_lines(boxes: list[_Box]) -> list[list[_Box]]:
    """세로 가운데가 상자 높이 중앙값의 절반 안에 있는 상자를 같은 줄로 묶는다. 줄 안은 왼쪽부터다."""
    if not boxes:
        return []
    tolerance = median(box.height for box in boxes) / 2
    lines: list[list[_Box]] = []
    for box in sorted(boxes, key=lambda b: b.center):
        if lines and box.center - lines[-1][0].center <= tolerance:
            lines[-1].append(box)
        else:
            lines.append([box])
    return [sorted(line, key=lambda b: b.x0) for line in lines]


def _to_words(lines: list[list[_Box]], scale: float) -> list[Word]:
    """띄어쓰기로 나눠 PDF 단위의 단어로 바꾼다. 가로 위치는 글자 수에 비례해 나눈다.

    parser는 top이 거의 같아야 같은 줄로 보므로 한 줄의 모든 단어에 같은 top을 넣는다.
    """
    words = []
    for line in lines:
        top = line[0].center / scale
        start = len(words)
        for box in line:
            step = (box.x1 - box.x0) / max(len(box.text), 1)
            for part in re.finditer(r"\S+", box.text):
                words.append(
                    Word(
                        part.group(),
                        (box.x0 + step * part.start()) / scale,
                        (box.x0 + step * part.end()) / scale,
                        top,
                    )
                )
        words[start:] = _fix_height_unit(words[start:])
    return words


def _fix_height_unit(line: list[Word]) -> list[Word]:
    """키 줄에서 키 숫자 바로 뒤의 "m", "Cm"를 "cm"로 바꾼다.

    한국어 모델은 선명한 "cm"도 "m"로 읽을 때가 있다. 100~230인 키의 단위가 m일 수는 없다.
    """
    if not any(word.text.startswith(("키", "신장")) for word in line):
        return line
    low, high = ACCEPTED_RANGES["HEIGHT"]
    fixed = line[:1]
    for previous, word in zip(line, line[1:]):
        if (
            word.text.lower() in ("m", "cm")
            and NUMBER_PATTERN.fullmatch(previous.text)
            and low <= float(previous.text) <= high
        ):
            word = replace(word, text="cm")
        fixed.append(word)
    return fixed


def _count_hangul_lines(lines: list[list[_Box]]) -> int:
    """한글이 2자 이상 든 줄을 센다.

    옆으로 누운 글자도 PaddleOCR은 상자를 돌려 읽으므로, 가로로 긴 상자의 글자만 센다.
    """
    return sum(
        len(
            HANGUL_PATTERN.findall(
                "".join(box.text for box in line if box.x1 - box.x0 > box.height)
            )
        )
        >= 2
        for line in lines
    )


def _rotation(angle: int, lines: list[list[_Box]]) -> int:
    """PaddleOCR의 angle(시계 반대 방향)을 시계 방향 각도로 바꾼다. 읽힌 줄이 적으면 0이다."""
    if angle not in (90, 180, 270) or _count_hangul_lines(lines) < MIN_HANGUL_LINES:
        return 0
    return 360 - int(angle)
