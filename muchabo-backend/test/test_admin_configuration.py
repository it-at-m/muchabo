import asyncio
from collections.abc import AsyncGenerator
from contextlib import asynccontextmanager
from uuid import UUID

import httpx
import pytest
from admin_backend_client.api import ChatbotConfigControllerApi
from admin_backend_client.api_client import ApiClient
from admin_backend_client.configuration import Configuration
from admin_backend_client.models import ChatbotConfigResponseDTO

from muchabo.admin_config import lookup_configuration

CHATBOT_ID = UUID("123e4567-e89b-12d3-a456-426614174000")
ADMIN_BASE_URL = "https://admin.example"
ACTIVE_CONFIGURATION_URL = f"{ADMIN_BASE_URL}/chatbots/{CHATBOT_ID}/configuration"


@asynccontextmanager
async def _admin_api(
    handler: httpx.AsyncBaseTransport,
    base_url: str = ADMIN_BASE_URL,
) -> AsyncGenerator[ChatbotConfigControllerApi, None]:
    api_client = ApiClient(Configuration(host=base_url.rstrip("/")))
    api_client.rest_client.pool_manager = httpx.AsyncClient(transport=handler)
    try:
        yield ChatbotConfigControllerApi(api_client)
    finally:
        await api_client.close()


@pytest.mark.parametrize("status_code", [302, 401, 403, 404, 429, 500])
async def test_generated_active_operation_falls_back_on_non_2xx(status_code: int) -> None:
    requests: list[httpx.Request] = []

    def handler(request: httpx.Request) -> httpx.Response:
        requests.append(request)
        return httpx.Response(
            status_code,
            json={
                "model": {"modelName": "model-from-admin"},
                "prompt": "Selected prompt",
                "temperature": 0.4,
                "version": "older-version",
                "tools": [{"name": "ignored"}],
            },
        )

    async with _admin_api(httpx.MockTransport(handler)) as client:
        result = await lookup_configuration(client, CHATBOT_ID)

    assert result is None
    assert len(requests) == 1
    assert requests[0].method == "GET"
    assert str(requests[0].url) == ACTIVE_CONFIGURATION_URL
    assert "authorization" not in requests[0].headers


async def test_generated_active_operation_returns_the_response_dto() -> None:
    payload = {
        "model": {"modelName": "model-from-admin"},
        "prompt": "Selected prompt",
        "temperature": 0.4,
        "version": "older-version",
        "tools": [{"name": "ignored"}],
    }
    requests: list[httpx.Request] = []

    def handler(request: httpx.Request) -> httpx.Response:
        requests.append(request)
        return httpx.Response(200, json=payload)

    async with _admin_api(httpx.MockTransport(handler), base_url=f"{ADMIN_BASE_URL}/") as client:
        result = await lookup_configuration(client, CHATBOT_ID)

    assert result == ChatbotConfigResponseDTO.from_dict(payload)
    assert len(requests) == 1
    assert requests[0].method == "GET"
    assert str(requests[0].url) == ACTIVE_CONFIGURATION_URL


async def test_malformed_json_is_a_lookup_failure() -> None:
    async with _admin_api(httpx.MockTransport(lambda request: httpx.Response(200, content=b"not-json"))) as client:
        result = await lookup_configuration(client, CHATBOT_ID)

    assert result is None


async def test_unknown_response_charset_is_a_lookup_failure() -> None:
    response = httpx.Response(
        200,
        content=b"{}",
        headers={"content-type": "application/json; charset=unknown-charset"},
    )
    async with _admin_api(httpx.MockTransport(lambda request: response)) as client:
        result = await lookup_configuration(client, CHATBOT_ID)

    assert result is None


@pytest.mark.parametrize(
    "payload",
    [
        {"model": {"modelName": 7}, "prompt": "Admin prompt", "temperature": 0.3},
        {"model": {"modelName": "admin-model"}, "prompt": 7, "temperature": 0.3},
        {"model": {"modelName": "admin-model"}, "prompt": "Admin prompt", "temperature": True},
    ],
)
async def test_invalid_admin_values_are_a_lookup_failure(payload: dict[str, object]) -> None:
    async with _admin_api(httpx.MockTransport(lambda request: httpx.Response(200, json=payload))) as client:
        result = await lookup_configuration(client, CHATBOT_ID)

    assert result is None


async def test_generated_client_type_error_for_malformed_tool_assignments_is_a_lookup_failure() -> None:
    payload = {
        "model": {"modelName": "admin-model"},
        "prompt": "Admin prompt",
        "temperature": 0.3,
        "tools": 7,
    }
    async with _admin_api(httpx.MockTransport(lambda request: httpx.Response(200, json=payload))) as client:
        result = await lookup_configuration(client, CHATBOT_ID)

    assert result is None


async def test_missing_base_url_does_not_call_admin() -> None:
    assert await lookup_configuration(None, CHATBOT_ID) is None


async def test_network_failure_and_invalid_base_url_fall_back() -> None:
    def fail_request(request: httpx.Request) -> httpx.Response:
        raise httpx.ConnectError("must never be returned to caller", request=request)

    async with _admin_api(httpx.MockTransport(fail_request)) as client:
        unavailable = await lookup_configuration(client, CHATBOT_ID)
    async with _admin_api(
        httpx.MockTransport(fail_request),
        base_url="https://admin.example:bad",
    ) as client:
        invalid_url = await lookup_configuration(client, CHATBOT_ID)

    assert unavailable is None
    assert invalid_url is None


async def test_timeout_is_bounded_by_two_second_overall_deadline() -> None:
    async def slow_handler(request: httpx.Request) -> httpx.Response:
        await asyncio.sleep(5)
        return httpx.Response(200, json={})

    async with _admin_api(httpx.MockTransport(slow_handler)) as client:
        started = asyncio.get_running_loop().time()
        result = await lookup_configuration(client, CHATBOT_ID)
        elapsed = asyncio.get_running_loop().time() - started

    assert result is None
    assert 1.8 <= elapsed < 2.5


async def test_cancellation_is_propagated_without_fallback_work() -> None:
    started = asyncio.Event()

    async def waiting_handler(request: httpx.Request) -> httpx.Response:
        started.set()
        await asyncio.Event().wait()
        return httpx.Response(200, json={})

    async with _admin_api(httpx.MockTransport(waiting_handler)) as client:
        task = asyncio.create_task(
            lookup_configuration(
                client,
                CHATBOT_ID,
            )
        )
        await started.wait()
        task.cancel()
        with pytest.raises(asyncio.CancelledError):
            await task
