"""콘텐츠를 소제목 단위 조각으로 나눈다. 원문의 글자는 고치지 않는다(PY-13)."""

import hashlib
import re
from dataclasses import dataclass
from html.parser import HTMLParser

from health_contents.kdca_client import Content

MAX_CHARS = 1500
SOURCE_URL = (
    "https://health.kdca.go.kr/healthinfo/biz/health/gnrlzHealthInfo/gnrlzHealthInfo/"
    "gnrlzHealthInfoView.do?cntnts_sn="
)
# 1,500자를 넘으면 빈 줄, 줄바꿈, 문장 끝 순서로 자를 곳을 찾는다.
BOUNDARIES = (r"\n\s*\n", r"\n", r"[.!?]\s+")
# "LDL < 100" 같은 글은 태그로 보지 않는다.
HTML_PATTERN = re.compile(r"</?[a-zA-Z][^<>]*>|&#?\w+;")
ADDRESS_STARTS = ("http://", "https://", "/")


@dataclass
class Chunk:
    id: str
    content_id: str
    title: str
    section: str
    section_no: int
    part: str
    text: str
    keywords: list[str]
    source_url: str
    content_hash: str


def split_content(content: Content) -> list[Chunk]:
    """참고문헌, 빈 본문, 파일 주소만 있는 본문은 빼고, 연관 주제어는 keywords로 옮긴다."""
    keywords: list[str] = []
    sections: list[tuple[str, str]] = []
    for name, body in content.sections:
        text = _plain_text(body)
        compact_name = "".join(name.split())
        if compact_name == "연관주제어":
            keywords = [word.strip() for word in re.split(r"[,\n]", text) if word.strip()]
        elif compact_name != "참고문헌" and text and not _only_addresses(text):
            sections.append((name, text))

    chunks = []
    for section_no, (name, text) in enumerate(sections, start=1):
        pieces = _split(text)
        for index, piece in enumerate(pieces, start=1):
            part = f"{index}/{len(pieces)}"
            digest = hashlib.sha256(
                "\n".join((content.title, name, part, piece)).encode()
            ).hexdigest()
            chunks.append(
                Chunk(
                    id=f"{content.content_id}:{section_no}:{index}:{digest[:12]}",
                    content_id=content.content_id,
                    title=content.title,
                    section=name,
                    section_no=section_no,
                    part=part,
                    text=piece,
                    keywords=keywords,
                    source_url=SOURCE_URL + content.content_id,
                    content_hash=digest,
                )
            )
    return chunks


def _only_addresses(text: str) -> bool:
    return all(word.startswith(ADDRESS_STARTS) for word in text.split())


def _split(text: str) -> list[str]:
    """겹치지 않게 자른다. 결과를 이어 붙이면 받은 글과 똑같다."""
    pieces = []
    while len(text) > MAX_CHARS:
        cut = MAX_CHARS
        for boundary in BOUNDARIES:
            ends = [match.end() for match in re.finditer(boundary, text[:MAX_CHARS])]
            if ends:
                cut = ends[-1]
                break
        pieces.append(text[:cut])
        text = text[cut:]
    pieces.append(text)
    return pieces


class _TextExtractor(HTMLParser):
    BLOCKS = {
        "p", "div", "li", "ul", "ol", "dl", "dt", "dd", "tr", "table", "caption", "pre",
        "blockquote", "section", "article", "h1", "h2", "h3", "h4", "h5", "h6",
    }
    # 글자 모양만 바꾸는 태그. 태그만 없애고 안의 글은 이어 붙인다.
    INLINE = {
        "a", "b", "strong", "i", "em", "u", "span", "font", "sub", "img", "hr", "thead",
        "tbody", "colgroup", "col", "center", "figure", "figcaption", "mark", "small",
    }

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.parts: list[str] = []
        self.skipping = 0

    def handle_starttag(self, tag: str, attrs: list) -> None:
        if tag in ("script", "style"):
            self.skipping += 1
        elif tag == "br" or tag in self.BLOCKS:
            self.parts.append("\n")
        elif tag in ("td", "th"):
            self.parts.append(" ")
        elif tag == "sup":
            # 10<sup>9</sup>가 109로 읽히면 수치의 뜻이 바뀐다.
            self.parts.append("^")
        elif tag not in self.INLINE:
            # "<BMI 25>"처럼 태그 모양을 한 본문 글은 남긴다.
            self.parts.append(self.get_starttag_text())

    def handle_endtag(self, tag: str) -> None:
        if tag in ("script", "style"):
            self.skipping = max(self.skipping - 1, 0)
        elif tag in self.BLOCKS:
            self.parts.append("\n")

    def handle_data(self, data: str) -> None:
        if not self.skipping:
            self.parts.append(data)


def _plain_text(body: str) -> str:
    """HTML이면 태그만 없애고 문단 줄바꿈은 남긴다."""
    body = body.replace("\r\n", "\n")
    if not HTML_PATTERN.search(body):
        return body.strip()
    extractor = _TextExtractor()
    extractor.feed(body)
    extractor.close()
    text = "".join(extractor.parts).replace("\xa0", " ")
    text = re.sub(r"[ \t]*\n[ \t]*", "\n", text)
    return re.sub(r"\n{3,}", "\n\n", text).strip()
