"""결과지 읽기 주소의 토큰·크기·형식 검사. 모든 값은 명백한 가짜다."""

from collections.abc import Callable

import pytest
from fastapi.testclient import TestClient

from extraction.router import MAX_PDF_BYTES
from main import app

URL = "/internal/extractions"
FAKE_TOKEN = "fake-service-token"
HEADERS = {"X-Service-Token": FAKE_TOKEN, "Content-Type": "application/pdf"}

client = TestClient(app)


@pytest.fixture(autouse=True)
def service_token(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.setenv("AI_SERVICE_TOKEN", FAKE_TOKEN)


def test_requires_service_token(
    monkeypatch: pytest.MonkeyPatch,
    record_property: Callable[[str, object], None],
) -> None:
    """토큰 헤더가 없거나 다르면 401, 서버에 토큰 설정이 없으면 503."""
    record_property("test_id", "UT-AI-HEALTH-001")

    assert client.post(URL, content=b"%PDF-").status_code == 401
    for wrong in (b"wrong", "가짜토큰".encode()):
        response = client.post(
            URL, content=b"%PDF-", headers={"X-Service-Token": wrong}
        )
        assert response.status_code == 401

    monkeypatch.setenv("AI_SERVICE_TOKEN", "")
    assert client.post(URL, content=b"%PDF-", headers=HEADERS).status_code == 503


def test_rejects_too_large_body(
    record_property: Callable[[str, object], None],
) -> None:
    """10MB까지는 받고 1바이트라도 넘으면 413."""
    record_property("test_id", "UT-AI-HEALTH-002")
    largest = b"%PDF-".ljust(MAX_PDF_BYTES, b"0")

    assert client.post(URL, content=largest, headers=HEADERS).status_code == 200
    assert client.post(URL, content=largest + b"0", headers=HEADERS).status_code == 413


def test_rejects_non_pdf(record_property: Callable[[str, object], None]) -> None:
    """PDF가 아니면 200에 FAILED/INVALID_PDF로 답하고, JSON 이름은 camelCase다."""
    record_property("test_id", "UT-AI-HEALTH-003")

    response = client.post(URL, content=b"not a pdf", headers=HEADERS)

    assert response.status_code == 200
    assert response.json() == {
        "status": "FAILED",
        "errorCode": "INVALID_PDF",
        "name": None,
        "examinedOn": None,
        "judgments": [],
        "overallFinding": None,
        "items": [],
    }
