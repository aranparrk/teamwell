"""건강정보 모으기. 질병관리청·OpenAI·Atlas는 부르지 않고, 글과 값은 모두 직접 지은 가짜다."""

import asyncio
import logging
import ssl
from collections.abc import Callable

import httpx2
import pytest
from fastapi.testclient import TestClient
from pymongo import UpdateMany

import openai_client
from health_contents import kdca_client, router, sync
from health_contents.chunker import MAX_CHARS, split_content
from health_contents.errors import ContentError
from health_contents.kdca_client import Content
from main import app
from settings import Settings

FAKE_TOKEN = "fake-service-token"
FAKE_KDCA_TOKEN = "FAKEKDCA0000"
IDS = ("1111", "2222")
Record = Callable[[str, object], None]

client = TestClient(app)


def xml(content_id: str, sections: list[tuple[str, str]], code: str = "S001") -> bytes:
    body = "".join(
        f"<cntntsCl><CNTNTS_CL_NM>{name}</CNTNTS_CL_NM>"
        f"<CNTNTS_CL_CN><![CDATA[{text}]]></CNTNTS_CL_CN></cntntsCl>"
        for name, text in sections
    )
    return (
        f"<XML><HEAD><CODE>{code}</CODE></HEAD><svc><CNTNTSSJ>가짜 제목</CNTNTSSJ>"
        f"<CNTNTS_SN>{content_id}</CNTNTS_SN><cntntsClList>{body}</cntntsClList></svc></XML>"
    ).encode()


class FakeCollection:
    """store.py가 쓰는 동작만 흉내 낸다."""

    def __init__(self) -> None:
        self.documents: dict[str, dict] = {}

    @property
    def database(self) -> "FakeCollection":
        return self

    async def command(self, name: str) -> None:
        pass

    def _matches(self, document: dict, query: dict) -> bool:
        for key, value in query.items():
            if isinstance(value, dict):
                if document.get(key) in value["$nin"]:
                    return False
            elif document.get(key) != value:
                return False
        return True

    async def find(self, query: dict, projection: dict):
        for document in [d for d in self.documents.values() if self._matches(d, query)]:
            yield dict(document)

    async def update_many(self, query: dict, update: dict):
        found = [d for d in self.documents.values() if self._matches(d, query)]
        for document in found:
            document.update(update["$set"])
        return type("Result", (), {"modified_count": len(found)})

    async def bulk_write(self, operations: list) -> None:
        for operation in operations:
            query, update = operation._filter, operation._doc
            if isinstance(operation, UpdateMany):
                await self.update_many(query, update)
                continue
            key = query["_id"]
            if key not in self.documents:
                assert operation._upsert
                self.documents[key] = {"_id": key}
            self.documents[key].update(update["$set"])


class FakeClient:
    def __init__(self, collection: FakeCollection) -> None:
        self.collection = collection

    def __getitem__(self, name: str) -> dict:
        return {"health_contents": self.collection}

    async def __aenter__(self) -> "FakeClient":
        return self

    async def __aexit__(self, *args: object) -> None:
        pass


@pytest.fixture(autouse=True)
def settings_env(monkeypatch: pytest.MonkeyPatch) -> None:
    for name, value in {
        "AI_SERVICE_TOKEN": FAKE_TOKEN,
        "RAG_ENGINE": "atlas",
        "OPENAI_API_KEY": "fake-openai-key",
        "MONGODB_URI": "mongodb://fake.invalid",
        "KDCA_API_TOKEN": FAKE_KDCA_TOKEN,
    }.items():
        monkeypatch.setenv(name, value)


class World:
    """가짜 원문, 가짜 저장소, 임베딩 호출 기록."""

    def __init__(self) -> None:
        self.collection = FakeCollection()
        self.sources = {
            content_id: [("개요", f"{content_id} 개요 글"), ("예방", f"{content_id} 예방 글")]
            for content_id in IDS
        }
        self.broken: set[str] = set()
        self.embedded: list[str] = []

    def respond(self, request: httpx2.Request) -> httpx2.Response:
        content_id = request.url.params["cntntsSn"]
        if content_id in self.broken:
            return httpx2.Response(500)
        return httpx2.Response(201, content=xml(content_id, self.sources[content_id]))

    async def embed(self, texts: list[str], api_key: str, model: str) -> list[list[float]]:
        self.embedded += texts
        return [[0.0] for _ in texts]

    def run(self) -> sync.SyncResult:
        return asyncio.run(sync.sync_health_contents(Settings()))

    def active(self) -> list[str]:
        return sorted(d["text"] for d in self.collection.documents.values() if d["active"])


@pytest.fixture
def world(monkeypatch: pytest.MonkeyPatch) -> World:
    world = World()
    real_client = httpx2.AsyncClient
    monkeypatch.setattr(sync, "CONTENT_IDS", IDS)
    monkeypatch.setattr(sync, "create_client", lambda uri: FakeClient(world.collection))
    monkeypatch.setattr(
        sync.httpx2,
        "AsyncClient",
        lambda **_: real_client(transport=httpx2.MockTransport(world.respond)),
    )
    monkeypatch.setattr(openai_client, "embed_documents", world.embed)
    return world


def test_splits_by_section_without_references(record_property: Record) -> None:
    """소제목 1개가 조각 1개다. 참고문헌·빈 본문·주소만 있는 본문은 빼고 연관 주제어는 keywords다."""
    record_property("test_id", "UT-AI-HEALTH-015")
    content = Content(
        "1111",
        "가짜 제목",
        [
            ("개요", "<p>첫 문단 &amp; 수치 &lt; 100</p><p>둘째 문단</p>"),
            ("예방", "LDL < 100 이면 좋습니다."),
            ("그림", "https://example.invalid/file.jpg"),
            ("빈 칸", "<p>&nbsp;</p>"),
            ("참고문헌", "가짜 문헌"),
            ("연관 주제어", "가짜, 연습"),
        ],
    )

    chunks = split_content(content)

    assert [(c.section, c.section_no, c.part, c.text) for c in chunks] == [
        ("개요", 1, "1/1", "첫 문단 & 수치 < 100\n\n둘째 문단"),
        ("예방", 2, "1/1", "LDL < 100 이면 좋습니다."),
    ]
    assert all(c.keywords == ["가짜", "연습"] for c in chunks)
    assert chunks[0].source_url.endswith("cntnts_sn=1111")


def test_splits_long_section_at_paragraph(record_property: Record) -> None:
    """1,500자는 한 조각, 1,501자는 문단에서 나누고 이으면 원문과 같다."""
    record_property("test_id", "UT-AI-HEALTH-016")
    exact = "가" * MAX_CHARS
    longer = "가" * 1000 + "\n\n" + "나" * 499
    unbroken = "다" * (MAX_CHARS * 2 + 1)

    assert [c.text for c in split_content(Content("1", "t", [("s", exact)]))] == [exact]
    chunks = split_content(Content("1", "t", [("s", longer)]))
    assert [c.part for c in chunks] == ["1/2", "2/2"]
    assert chunks[0].text == "가" * 1000 + "\n\n"
    assert "".join(c.text for c in chunks) == longer
    pieces = [c.text for c in split_content(Content("1", "t", [("s", unbroken)]))]
    assert "".join(pieces) == unbroken and max(map(len, pieces)) == MAX_CHARS


def test_syncs_only_changes(world: World, record_property: Record) -> None:
    """그대로면 임베딩도 새 문서도 없다. 바뀐 조각만 새로 넣고 옛 조각은 active=false로 남긴다."""
    record_property("test_id", "UT-AI-HEALTH-017")

    first = world.run()
    assert (first.added, first.unchanged, len(world.collection.documents)) == (4, 0, 4)

    world.embedded.clear()
    second = world.run()
    assert (second.added, second.unchanged, second.deactivated) == (0, 4, 0)
    assert world.embedded == [] and len(world.collection.documents) == 4

    world.sources["1111"][1] = ("예방", "바뀐 예방 글")
    third = world.run()
    assert (third.added, third.unchanged, third.deactivated) == (1, 3, 1)
    assert world.embedded == ["가짜 제목\n예방\n바뀐 예방 글"]
    assert len(world.collection.documents) == 5 and "1111 예방 글" not in world.active()

    # 원문이 돌아오면 옛 문서를 다시 켠다.
    world.embedded.clear()
    world.sources["1111"][1] = ("예방", "1111 예방 글")
    fourth = world.run()
    assert (fourth.added, fourth.deactivated, world.embedded) == (1, 1, [])
    assert len(world.collection.documents) == 5 and "1111 예방 글" in world.active()


def test_failed_content_keeps_old_chunks(
    world: World, record_property: Record, monkeypatch: pytest.MonkeyPatch
) -> None:
    """받기에 실패한 콘텐츠는 그대로 두고 나머지는 계속한다. 목록에서 뺀 콘텐츠만 끈다."""
    record_property("test_id", "UT-AI-HEALTH-041")
    world.run()
    world.broken.add("1111")
    world.sources["2222"][0] = ("개요", "바뀐 개요 글")

    result = world.run()

    assert [(f.content_id, f.reason) for f in result.failed] == [("1111", "KDCA_UNAVAILABLE")]
    assert world.active() == ["1111 개요 글", "1111 예방 글", "2222 예방 글", "바뀐 개요 글"]

    monkeypatch.setattr(sync, "CONTENT_IDS", ("2222",))
    assert world.run().deactivated == 2
    assert world.active() == ["2222 예방 글", "바뀐 개요 글"]


def test_token_never_reaches_logs(
    world: World, record_property: Record, caplog: pytest.LogCaptureFixture
) -> None:
    """성공해도 실패해도 로그와 응답에 질병관리청 토큰이 없다."""
    record_property("test_id", "UT-AI-HEALTH-042")
    caplog.set_level(logging.DEBUG)

    def fail(request: httpx2.Request) -> httpx2.Response:
        if request.url.params["cntntsSn"] == "1111":
            raise httpx2.ConnectError(f"연결 실패 {request.url}")
        return World.respond(world, request)

    world.respond = fail
    response = client.post(
        "/internal/health-contents/sync", headers={"X-Service-Token": FAKE_TOKEN}
    )

    assert response.json() == {
        "checked": 2,
        "added": 2,
        "deactivated": 0,
        "unchanged": 0,
        "failed": [{"contentId": "1111", "reason": "KDCA_UNAVAILABLE"}],
    }
    assert FAKE_KDCA_TOKEN not in caplog.text and FAKE_KDCA_TOKEN not in response.text
    assert "contentId=1111" in caplog.text


def test_sync_address_rejects(
    world: World, record_property: Record, monkeypatch: pytest.MonkeyPatch
) -> None:
    """토큰이 다르면 401, 설정이 없거나 연습 모드면 503, 도는 중이면 409."""
    record_property("test_id", "UT-AI-HEALTH-043")
    url = "/internal/health-contents/sync"
    headers = {"X-Service-Token": FAKE_TOKEN}

    assert client.post(url).status_code == 401
    assert client.post(url, headers={"X-Service-Token": "wrong"}).status_code == 401
    for name, value in (("RAG_ENGINE", "stub"), ("RAG_ENGINE", ""), ("KDCA_API_TOKEN", "")):
        with monkeypatch.context() as patch:
            patch.setenv(name, value)
            assert client.post(url, headers=headers).status_code == 503
    with monkeypatch.context() as patch:
        running = asyncio.Lock()
        asyncio.run(running.acquire())
        patch.setattr(router, "_running", running)
        assert client.post(url, headers=headers).status_code == 409


@pytest.mark.parametrize(
    ("body", "reason"),
    [
        (xml("1111", [], code="E001"), "KDCA_REJECTED"),
        (xml("9999", []), "PARSE_FAILED"),
        (b"<!DOCTYPE x><XML/>", "PARSE_FAILED"),
        (b"<XML>", "PARSE_FAILED"),
        (b'<?xml version="1.0" encoding="EUC-KR"?><XML/>', "PARSE_FAILED"),
        (xml("1111", [("s", "x")]).replace(b"<![CDATA[x]]>", b"a<b>c</b>d"), "PARSE_FAILED"),
    ],
)
def test_rejects_bad_response(body: bytes, reason: str, record_property: Record) -> None:
    """성공 코드가 아니거나 번호가 다르거나 XML이 이상하면 저장하지 않는다."""
    record_property("test_id", "UT-AI-HEALTH-044")

    with pytest.raises(ContentError) as error:
        kdca_client.parse(body, "1111")

    assert error.value.reason == reason


def test_html_keeps_text(record_property: Record) -> None:
    """태그만 없앤다. 짝 없는 태그, 태그 모양의 글, 위 첨자, 주소 뒤의 설명이 빠지거나 바뀌지 않는다."""
    record_property("test_id", "UT-AI-HEALTH-045")
    addresses = " ".join(f"/files/{'a' * 30}/{number}.jpg" for number in range(8))
    bodies = [
        ("<p>앞</p></style><p>뒤</p>", "앞\n\n뒤"),
        ("<p>정상은 <BMI 25> 이다</p>", "정상은 <BMI 25> 이다"),
        ("<p>10<sup>9</sup>/L</p>", "10^9/L"),
        ("<dl><dt>용어</dt><dd>뜻</dd></dl>", "용어\n\n뜻"),
        (f"{addresses} 그림 설명", f"{addresses} 그림 설명"),
    ]

    for body, expected in bodies:
        assert [c.text for c in split_content(Content("1", "t", [("s", body)]))] == [expected]


@pytest.mark.parametrize(("status", "accepted"), [(200, True), (201, True), (301, False)])
def test_accepts_success_status(status: int, accepted: bool, record_property: Record) -> None:
    """질병관리청의 성공 응답은 201이다. 다른 주소로 넘기는 응답은 받지 않는다."""
    record_property("test_id", "UT-AI-HEALTH-046")

    async def fetch() -> Content:
        transport = httpx2.MockTransport(
            lambda request: httpx2.Response(status, content=xml("1111", [("개요", "가짜 글")]))
        )
        async with httpx2.AsyncClient(transport=transport) as http:
            return await kdca_client.fetch(http, "1111", FAKE_KDCA_TOKEN)

    if accepted:
        assert asyncio.run(fetch()).sections == [("개요", "가짜 글")]
    else:
        with pytest.raises(ContentError) as error:
            asyncio.run(fetch())
        assert error.value.reason == "KDCA_REJECTED"


def test_kdca_client_keeps_certificate_check(
    record_property: Record, monkeypatch: pytest.MonkeyPatch
) -> None:
    """옛 서버 연결을 허용해도 인증서와 주소 확인은 켜 둔다. 주소는 https다."""
    record_property("test_id", "UT-AI-HEALTH-047")
    options: dict = {}
    monkeypatch.setattr(kdca_client.httpx2, "AsyncClient", lambda **given: options.update(given))

    kdca_client.create_client()

    context = options["verify"]
    assert context.options & ssl.OP_LEGACY_SERVER_CONNECT
    assert context.verify_mode == ssl.CERT_REQUIRED and context.check_hostname
    assert kdca_client.URL.startswith("https://")


def test_title_only_response_keeps_old_chunks(world: World, record_property: Record) -> None:
    """제목만 오고 본문이 없으면 실패로 남기고 저장해 둔 조각은 그대로 둔다."""
    record_property("test_id", "UT-AI-HEALTH-048")
    world.run()
    before = world.active()
    world.embedded.clear()
    world.sources["1111"] = []

    result = world.run()

    assert [(f.content_id, f.reason) for f in result.failed] == [("1111", "PARSE_FAILED")]
    assert world.active() == before and world.embedded == []
