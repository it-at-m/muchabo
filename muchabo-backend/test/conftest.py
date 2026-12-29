from collections.abc import AsyncIterator

import pytest
from fastapi import FastAPI
from httpx import ASGITransport, AsyncClient

from muchabo.app import app
from muchabo.settings import Settings


@pytest.fixture
async def runtime_client() -> AsyncIterator[AsyncClient]:
    async with app.router.lifespan_context(app):
        app.state.settings = Settings(_env_file=None)
        async with AsyncClient(transport=ASGITransport(app=app), base_url="http://testserver") as client:
            yield client


@pytest.fixture
def application() -> FastAPI:
    return app
