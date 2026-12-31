"""결과지 읽기 주소의 토큰·크기·형식 검사. 모든 값은 명백한 가짜다."""

import logging
from collections.abc import Callable
from pathlib import Path

import pytest
from fastapi.testclient import TestClient

from extraction.router import MAX_PDF_BYTES
from main import app

URL = "/internal/extractions"
FIXTURES = Path(__file__).parent / "fixtures"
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
        "pageRotations": None,
    }


def _extract(filename: str) -> dict:
    pdf = (FIXTURES / filename).read_bytes()
    response = client.post(URL, content=pdf, headers=HEADERS)
    assert response.status_code == 200
    return response.json()


def test_encrypted_pdf(record_property: Callable[[str, object], None]) -> None:
    """비밀번호가 걸린 PDF는 ENCRYPTED_PDF, 깨진 PDF는 INVALID_PDF다."""
    record_property("test_id", "UT-AI-HEALTH-004")

    assert _extract("sample_encrypted.pdf")["errorCode"] == "ENCRYPTED_PDF"
    broken = client.post(URL, content=b"%PDF-1.7 broken", headers=HEADERS)
    assert broken.json()["errorCode"] == "INVALID_PDF"


def test_pdf_without_text(record_property: Callable[[str, object], None]) -> None:
    """글자가 없는 PDF(사진)는 OCR_DISABLED다."""
    record_property("test_id", "UT-AI-HEALTH-005")

    body = _extract("sample_image_only.pdf")

    assert (body["status"], body["errorCode"]) == ("FAILED", "OCR_DISABLED")


def test_reads_sample_without_logging_contents(
    record_property: Callable[[str, object], None],
    caplog: pytest.LogCaptureFixture,
) -> None:
    """가짜 결과지 전체를 읽고, 로그에 이름과 읽은 글자를 남기지 않는다."""
    record_property("test_id", "UT-AI-HEALTH-011")
    caplog.set_level(logging.DEBUG)

    body = _extract("sample_ok.pdf")

    assert body["status"] == "SUCCEEDED"
    assert body["errorCode"] is None
    assert body["name"] == "테스트직원일"
    assert body["examinedOn"] == "2026-11-20"
    assert body["judgments"] == ["NORMAL_B"]
    assert body["overallFinding"].startswith("생활습관 관리: ")
    assert {i["itemCode"]: i["numericValue"] or i["textValue"] for i in body["items"]} == {
        "HEIGHT": "170",
        "WEIGHT": "65",
        "SYSTOLIC_BP": "118",
        "DIASTOLIC_BP": "76",
        "FBS": "110",
        "TOTAL_CHOLESTEROL": "185",
        "URINE_PROTEIN": "음성",
    }
    for secret in ("테스트직원일", "공복혈당", "2026.11.20", "가짜 소견"):
        assert secret not in caplog.text
