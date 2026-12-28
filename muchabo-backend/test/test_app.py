import httpx
import pytest
from fastapi.testclient import TestClient

from muchabo.app import app
from muchabo.settings import Settings


def test_healthz() -> None:
    client = TestClient(app)

    response = client.get("/api/healthz")

    assert response.status_code == 200
    assert response.json() == {"status": "ok"}


def test_lifespan_owns_and_closes_generated_admin_client(monkeypatch: pytest.MonkeyPatch) -> None:
    monkeypatch.setattr(
        "muchabo.app.settings",
        Settings(_env_file=None, admin_base_url="https://admin.example/"),
    )
    with TestClient(app) as client:
        admin_api_client = app.state.admin_config_api.api_client
        assert admin_api_client.configuration.host == "https://admin.example"
        generated_transport = httpx.AsyncClient()
        admin_api_client.rest_client.pool_manager = generated_transport
        assert not generated_transport.is_closed
        assert client.get("/").json() == {"message": "muchabo backend is running"}

    assert generated_transport.is_closed
