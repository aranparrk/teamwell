"""쪽별 "단어와 위치"에서 검진 정보를 찾는다.

PDF 라이브러리를 모른다. 사진 글자 읽기(#168)에서도 이 모듈을 쓴다.
확실하지 않으면 비운다. 틀린 값을 넣는 것보다 비워 두는 것이 낫다.
"""

import re
import unicodedata
from dataclasses import dataclass
from datetime import date

from extraction.items import ITEMS, ItemSpec
from extraction.schemas import ExtractionItem, JudgmentCode


@dataclass(frozen=True)
class Word:
    text: str
    x0: float
    x1: float
    top: float


@dataclass(frozen=True)
class Findings:
    """읽은 값. 못 읽은 값은 None이거나 빈 목록이다."""

    name: str | None
    examined_on: date | None
    judgments: list[JudgmentCode]
    overall_finding: str | None
    items: list[ExtractionItem]


Line = list[str]

LINE_TOLERANCE = 3.0
# 이름 칸 오른쪽에서 이만큼 넘게 떨어진 글자는 다른 칸으로 본다.
NAME_MAX_GAP = 100.0
# 이름을 한 글자씩 띄어 쓴 경우 이 간격까지 잇는다.
NAME_PART_GAP = 20.0

MAX_TEXT_VALUE = 500
MAX_UNIT = 30
MAX_REFERENCE_RANGE = 100
# DB의 TEXT 칸(65,535바이트)에 들어가지 않는 값은 자르지 않고 버린다.
MAX_FINDING_BYTES = 65_535

MARKED_BOXES = "■☑☒✓✔√"
EMPTY_BOXES = "□☐"
BOX_PATTERN = re.compile(f"([{MARKED_BOXES}{EMPTY_BOXES}])")
JUDGMENT_NAMES: dict[str, JudgmentCode] = {
    "정상A": "NORMAL_A",
    "정상B": "NORMAL_B",
    "정상B(경계)": "NORMAL_B",
    "일반질환의심": "GENERAL_DISEASE_SUSPECTED",
    "고혈압당뇨병질환의심": "HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED",
    "고혈압당뇨병이상지질혈증질환의심": "HYPERTENSION_DIABETES_DYSLIPIDEMIA_SUSPECTED",
    "유질환자": "UNDER_TREATMENT",
}
# 긴 이름부터 찾아야 "정상B(경계)"를 "정상B"로 두 번 세지 않는다.
JUDGMENT_PATTERN = re.compile(
    "|".join(re.escape(n) for n in sorted(JUDGMENT_NAMES, key=len, reverse=True))
)

FINDING_LABELS = ("의심 질환", "유질환", "생활습관 관리", "기타")
# 종합 소견 글이 끝난 것으로 보는 줄의 시작
FINDING_END = ("◆", "판정", "검진일", "성명", "수검자", "의사", "검진기관", "면허")
# 이름 자리 오른쪽에 올 수 있는 다른 칸의 제목
NOT_NAMES = (
    "주민등록번호",
    "생년월일",
    "성별",
    "나이",
    "연령",
    "검진일",
    "판정일",
    "사업장",
    "부서",
    "면허",
    "의사",
)
NAME_PATTERN = re.compile(r"[가-힣A-Za-z]{2,30}")
DATE_PATTERN = re.compile(r"(\d{4})[.\-/년](\d{1,2})[.\-/월](\d{1,2})")
NUMBER_PATTERN = re.compile(r"\d{1,10}(\.\d{1,4})?")
REFERENCE_PATTERN = re.compile(r"미만|이상|이하|초과|참고|~|\d-\d")
# 참고치가 "60 이상", "70 - 99"처럼 띄어 적혀 숫자 다음에 오는 말
REFERENCE_FOLLOWER = re.compile(r"(미만|이상|이하|초과|~|-).*")
URINE_PATTERN = re.compile(r"음성|약양성(±)?|양성(\(?[1-4]\+\)?)?|±|[1-4]\+")
# 두 값이 한 칸에 "120/80"처럼 묶여 적히는 경우. 칸 이름 바로 뒤의 값만 본다.
BLOOD_PRESSURE_PATTERN = re.compile(
    r"(?<!\S)혈압 ?(?:\( ?(?:최고 ?/ ?최저|수축기 ?/ ?이완기) ?\))? ?(?:\( ?mmHg ?\))? ?:? ?"
    r"(\d{2,3}) ?/ ?(\d{2,3})(?: ?mmHg)?(?!\S)",
    re.IGNORECASE,
)
HEIGHT_WEIGHT_PATTERN = re.compile(
    r"(?<!\S)(?:키|신장) ?(?:\( ?cm ?\))? ?(?:/|및|,|·) ?(?:몸무게|체중) ?(?:\( ?kg ?\))? ?:? ?"
    r"(\d{2,3}(?:\.\d)?)(?: ?cm)? ?/ ?(\d{2,3}(?:\.\d)?)(?: ?kg)?(?!\S)",
    re.IGNORECASE,
)
# 값 뒤에 또 있으면 어느 것이 결과인지 알 수 없는 숫자
EXTRA_NUMBER_PATTERN = re.compile(r"\d+(\.\d+)?(/\d+(\.\d+)?)?")
UNITS = {
    "cm",
    "kg",
    "kg/m2",
    "kg/m²",
    "kg/㎡",
    "mmhg",
    "g/dl",
    "mg/dl",
    "u/l",
    "iu/l",
    "ml/min",
    "ml/min/1.73m2",
    "ml/min/1.73m²",
    "ml/min/1.73㎡",
}


def parse(pages: list[list[Word]], today: date) -> Findings:
    """쪽별 단어에서 값을 찾는다. today는 미래 검진일을 거르는 한국 날짜다."""
    page_lines = [_to_lines(words) for words in pages]
    lines = [line for page in page_lines for line in page]
    return Findings(
        name=_find_name(pages),
        examined_on=_find_examined_on(lines, today),
        judgments=_find_judgments(page_lines),
        overall_finding=_find_overall_finding(page_lines),
        items=_find_items(lines),
    )


def _to_word_lines(words: list[Word]) -> list[list[Word]]:
    lines: list[list[Word]] = []
    for word in sorted(words, key=lambda w: (w.top, w.x0)):
        if lines and abs(word.top - lines[-1][0].top) <= LINE_TOLERANCE:
            lines[-1].append(word)
        else:
            lines.append([word])
    return [sorted(line, key=lambda w: w.x0) for line in lines]


def _to_lines(words: list[Word]) -> list[Line]:
    return [[w.text for w in line] for line in _to_word_lines(words)]


def _compact(text: str) -> str:
    """띄어쓰기와 가운뎃점을 없애고 전각 문자를 맞춘다."""
    # NFKC가 'ㆍ'를 다른 글자로 바꾸므로 가운뎃점을 먼저 지운다.
    return unicodedata.normalize("NFKC", re.sub(r"[\s·ㆍ‧・]", "", text))


def _after_label(line: Line, label: str) -> list[tuple[int, list[str]]]:
    """줄에서 label을 찾아 (시작 위치, 그 뒤 글자들)을 돌려준다. 단어 첫 글자부터만 찾는다."""
    target = _compact(label).upper()
    found = []
    for start in range(len(line)):
        joined = ""
        for end in range(start, len(line)):
            joined += _compact(line[end])
            if len(joined) >= len(target):
                if joined.upper().startswith(target):
                    rest = [joined[len(target) :], *line[end + 1 :]]
                    found.append((start, [w for w in rest if w]))
                break
    return found


def _find_name(pages: list[list[Word]]) -> str | None:
    lines = [line for words in pages for line in _to_word_lines(words)]
    for label in ("수검자 성명", "성명"):
        names = set()
        for line in lines:
            texts = [w.text for w in line]
            for start, rest in _after_label(texts, label):
                # 의사 성명과 섞이지 않게 한다.
                if "의사" in _compact("".join(texts[:start])):
                    continue
                if name := _name_right_of(line, start, rest):
                    names.add(name)
        if names:
            return names.pop() if len(names) == 1 else None
    return None


def _name_right_of(line: list[Word], start: int, rest: list[str]) -> str | None:
    """rest는 label 뒤 글자들이다. 가까이 붙은 단어만 이름으로 잇는다."""
    words = line[len(line) - len(rest) :] if rest else []
    if not words:
        return None
    previous = line[max(0, len(line) - len(rest) - 1)]
    if words[0].x0 - previous.x1 > NAME_MAX_GAP:
        return None
    parts: list[str] = []
    end = words[0].x0
    for text, word in zip(rest, words):
        value = _compact(text).lstrip(":")
        if word.x0 - end > NAME_PART_GAP or value.startswith(NOT_NAMES):
            break
        end = word.x1
        if value:
            # "홍길동(남)" 처럼 괄호로 붙은 정보는 뺀다.
            parts.append(value.split("(")[0])
            if "(" in value:
                break
    name = "".join(parts)
    return name if NAME_PATTERN.fullmatch(name) else None


def _find_examined_on(lines: list[Line], today: date) -> date | None:
    dates = set()
    for line in lines:
        for label in ("검진일자", "검진일"):
            found = _after_label(line, label)
            for _, rest in found:
                text = "".join(_compact(w) for w in rest).lstrip(":")
                if match := DATE_PATTERN.match(text):
                    try:
                        value = date(*map(int, match.groups()))
                    except ValueError:
                        continue
                    if value <= today:
                        dates.add(value)
            if found:
                break
    return dates.pop() if len(dates) == 1 else None


def _judgment_region(page_lines: list[list[Line]]) -> list[Line]:
    """"판정" 줄부터 "◆" 앞까지. 끝을 알 수 없으면 빈 목록이다."""
    for lines in page_lines:
        for index, line in enumerate(lines):
            rest = next(
                (rest for start, rest in _after_label(line, "판정") if start == 0), None
            )
            if rest is None:
                continue
            # "판정일", "판정의사"는 판정 줄이 아니다. "판정 일반 질환의심"은 판정 줄이다.
            after = _compact(rest[0]).rstrip(":") if rest else ""
            if after in ("일", "일자") or after.startswith("의사"):
                continue
            region = [rest]
            for following in lines[index + 1 :]:
                if any("◆" in word for word in following):
                    return region
                region.append(following)
    return []


def _split_boxes(line: Line) -> list[tuple[str | None, str]]:
    """줄을 (네모, 글) 조각으로 나눈다. 네모가 아닌 조각은 (None, 글)이다."""
    tokens: list[tuple[str | None, str]] = []
    for word in line:
        # 영문 V는 글 속에도 나오므로 혼자 있을 때만 표시로 본다.
        if word == "V":
            tokens.append(("✓", ""))
            continue
        for part in BOX_PATTERN.split(word):
            if BOX_PATTERN.fullmatch(part):
                tokens.append((part, ""))
            elif part:
                if tokens and tokens[-1][0] is None:
                    tokens[-1] = (None, tokens[-1][1] + part)
                else:
                    tokens.append((None, part))
    return tokens


def _find_judgments(page_lines: list[list[Line]]) -> list[JudgmentCode]:
    region = _judgment_region(page_lines)
    split = [_split_boxes(line) for line in region]
    if not any(box for tokens in split for box, _ in tokens):
        found = JUDGMENT_PATTERN.findall(" ".join(_compact("".join(l)) for l in region))
        return [JUDGMENT_NAMES[found[0]]] if len(found) == 1 else []

    marked: list[JudgmentCode] = []
    for tokens in split:
        if not any(box for box, _ in tokens):
            # 판정 이름만 있고 네모가 없는 줄이 있으면 표시를 다 확인하지 못한 것이다.
            text = _compact("".join(t for _, t in tokens))
            if text and not JUDGMENT_PATTERN.sub("", text):
                return []
            continue
        box_first = tokens[0][0] is not None
        box_last = tokens[-1][0] is not None
        if box_first == box_last:
            return []
        ordered = tokens if box_first else tokens[::-1]
        for index, (box, _) in enumerate(ordered):
            if box is None:
                continue
            following = ordered[index + 1] if index + 1 < len(ordered) else None
            if following is None or following[0] is not None:
                return []
            code = JUDGMENT_NAMES.get(_compact(following[1]))
            if box in MARKED_BOXES:
                if code is None:
                    return []
                marked.append(code)
    return list(dict.fromkeys(marked))


def _find_overall_finding(page_lines: list[list[Line]]) -> str | None:
    sections: list[str] = []
    for lines in page_lines:
        label: str | None = None
        for line in lines:
            joined = _compact("".join(line))
            if joined.startswith(("※", "*")):
                continue
            started = _finding_label(line)
            if started:
                label, rest = started
                if rest:
                    sections.append(f"{label}: {rest}")
            elif joined.startswith(FINDING_END) or BOX_PATTERN.search(joined):
                label = None
            elif label:
                text = " ".join(line)
                if sections and sections[-1].startswith(f"{label}:"):
                    sections[-1] += f" {text}"
                else:
                    sections.append(f"{label}: {text}")
    finding = "\n".join(sections)
    if not finding or len(finding.encode()) > MAX_FINDING_BYTES:
        return None
    return finding


def _finding_label(line: Line) -> tuple[str, str] | None:
    """소견 제목으로 시작하는 줄이면 (제목, 같은 줄의 나머지 글)."""
    for label in FINDING_LABELS:
        target = _compact(label)
        joined = ""
        for end, word in enumerate(line):
            joined += _compact(word)
            # "유질환자"처럼 뒤에 글자가 붙은 단어는 제목이 아니다.
            if joined.rstrip(":") == target:
                return label, " ".join(line[end + 1 :]).lstrip(": ")
            if joined.startswith(f"{target}:"):
                rest = [joined[len(target) + 1 :], *line[end + 1 :]]
                return label, " ".join(w for w in rest if w)
    return None


def _read_pair(
    line: Line, pattern: re.Pattern[str], codes: tuple[str, str], unit: tuple[str, str]
) -> dict[str, ExtractionItem]:
    """묶인 두 값을 나눈다. 두 숫자가 모두 분명하지 않으면 아무것도 돌려주지 않는다."""
    text = " ".join(unicodedata.normalize("NFKC", word) for word in line)
    matches = list(pattern.finditer(text))
    if len(matches) != 1:
        return {}
    after = text[matches[0].end() :].split()
    for index, word in enumerate(after):
        following = after[index + 1] if index + 1 < len(after) else ""
        # 바로 뒤에 "미만" 등이 오면 앞의 숫자 쌍은 결과가 아니라 참고치다.
        if index == 0 and REFERENCE_FOLLOWER.fullmatch(word):
            return {}
        if REFERENCE_PATTERN.search(word) or REFERENCE_FOLLOWER.fullmatch(following):
            break
        if EXTRA_NUMBER_PATTERN.fullmatch(word):
            return {}
    values = matches[0].groups()
    # 수축기가 이완기보다 크지 않으면 잘못 읽은 것이다.
    if codes[0] == "SYSTOLIC_BP" and int(values[0]) <= int(values[1]):
        return {}
    names = {spec.code: spec.name for spec in ITEMS}
    return {
        code: ExtractionItem(
            item_code=code,
            item_name=names[code],
            numeric_value=value,
            unit=printed if printed.lower() in text.lower() else None,
        )
        for code, value, printed in zip(codes, values, unit)
    }


def _find_pairs(lines: list[Line]) -> dict[str, list[ExtractionItem]]:
    found: dict[str, list[ExtractionItem]] = {}
    for line in lines:
        for pattern, codes, unit in (
            (BLOOD_PRESSURE_PATTERN, ("SYSTOLIC_BP", "DIASTOLIC_BP"), ("mmHg",) * 2),
            (HEIGHT_WEIGHT_PATTERN, ("HEIGHT", "WEIGHT"), ("cm", "kg")),
        ):
            for code, item in _read_pair(line, pattern, codes, unit).items():
                found.setdefault(code, []).append(item)
    return found


def _find_items(lines: list[Line]) -> list[ExtractionItem]:
    pairs = _find_pairs(lines)
    items = (_find_item(lines, spec, pairs.get(spec.code, [])) for spec in ITEMS)
    return [item for item in items if item]


def _find_item(
    lines: list[Line], spec: ItemSpec, paired: list[ExtractionItem]
) -> ExtractionItem | None:
    """같은 줄의 값이 하나로 정해질 때만 돌려준다. 여러 줄의 값이 서로 달라도 뺀다."""
    found = {item.numeric_value: item for item in paired}
    for line in lines:
        for alias in spec.aliases:
            matches = _after_label(line, alias)
            if not matches:
                continue
            rest = matches[0][1]
            # 이름 바로 뒤에 다른 글자가 붙어 있으면 다른 낱말이다.
            if rest and not _is_item_tail(line, alias, rest[0]):
                break
            values, item = _read_values(spec, rest)
            if len(values) > 1:
                return None
            if item:
                found[values[0]] = item
            break
    return next(iter(found.values())) if len(found) == 1 else None


def _is_item_tail(line: Line, alias: str, first: str) -> bool:
    """label이 단어 끝에서 끝났거나 괄호·콜론·숫자가 붙었는지 본다."""
    starts_new_word = first in [_compact(w) for w in line]
    return starts_new_word or first.startswith(("(", ":")) or first[0].isdigit()


def _read_values(
    spec: ItemSpec, rest: list[str]
) -> tuple[list[str], ExtractionItem | None]:
    unit = None
    values: list[str] = []
    reference: list[str] = []
    for index, word in enumerate(rest):
        text = word.strip(":")
        following = rest[index + 1] if index + 1 < len(rest) else ""
        if reference:
            reference.append(text)
        elif text.startswith("(") and text.endswith(")"):
            if text[1:-1].lower() in UNITS:
                unit = text[1:-1]
        elif REFERENCE_PATTERN.search(text) or (
            NUMBER_PATTERN.fullmatch(text) and REFERENCE_FOLLOWER.fullmatch(following)
        ):
            reference.append(text)
        elif text.lower() in UNITS:
            unit = text
        elif spec.is_text and URINE_PATTERN.fullmatch(text):
            values.append(text)
        elif not spec.is_text and NUMBER_PATTERN.fullmatch(text):
            values.append(text)
        elif BOX_PATTERN.search(text):
            return [], None
    if len(values) != 1:
        return values, None
    value = values[0]
    if spec.is_text and len(value) > MAX_TEXT_VALUE:
        return values, None
    reference_range = " ".join(reference) or None
    return values, ExtractionItem(
        item_code=spec.code,
        item_name=spec.name,
        numeric_value=None if spec.is_text else value,
        text_value=value if spec.is_text else None,
        unit=unit if unit and len(unit) <= MAX_UNIT else None,
        reference_range=(
            reference_range
            if reference_range and len(reference_range) <= MAX_REFERENCE_RANGE
            else None
        ),
    )
