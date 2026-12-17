from fastapi.testclient import TestClient

from main import app

client = TestClient(app)


def test_health_returns_up() -> None:
    """상태 확인 주소가 200과 UP을 돌려준다."""
    response = client.get("/health")

    assert response.status_code == 200
    assert response.json()["status"] == "UP"
