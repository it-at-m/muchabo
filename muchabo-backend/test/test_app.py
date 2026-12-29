import httpx
from fastapi.testclient import TestClient

from muchabo.app import app


def test_healthz() -> None:
    client = TestClient(app)

    response = client.get("/api/healthz")

    assert response.status_code == 200
    assert response.json() == {"status": "ok"}


def test_lifespan_owns_and_closes_shared_admin_http_client() -> None:
    with TestClient(app) as client:
        admin_http_client = app.state.admin_http_client
        assert isinstance(admin_http_client, httpx.AsyncClient)
        assert not admin_http_client.is_closed
        assert client.get("/").json() == {"message": "muchabo backend is running"}

    assert admin_http_client.is_closed
