import asyncio
from uuid import UUID

import httpx
import pytest

from muchabo.admin_config import lookup_configuration
from muchabo.settings import Settings

CHATBOT_ID = UUID("123e4567-e89b-12d3-a456-426614174000")
URL_TEMPLATE = "https://admin.example/chatbots/{chatbot_id}/configuration"


@pytest.mark.parametrize("status_code", [302, 401, 403, 404, 429, 500])
async def test_lookup_uses_one_chatbot_uuid_get_and_falls_back_on_non_2xx(
    status_code: int,
) -> None:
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

    async with httpx.AsyncClient(transport=httpx.MockTransport(handler)) as client:
        result = await lookup_configuration(
            client,
            CHATBOT_ID,
            Settings(_env_file=None, admin_config_url_template=URL_TEMPLATE),
        )

    assert result is None
    assert len(requests) == 1
    assert requests[0].method == "GET"
    assert str(requests[0].url) == URL_TEMPLATE.format(chatbot_id=CHATBOT_ID)


async def test_lookup_returns_admin_payload_without_version_or_tool_selection() -> None:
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

    async with httpx.AsyncClient(transport=httpx.MockTransport(handler)) as client:
        result = await lookup_configuration(
            client,
            CHATBOT_ID,
            Settings(_env_file=None, admin_config_url_template=URL_TEMPLATE),
        )

    assert result == payload
    assert len(requests) == 1


async def test_malformed_json_is_a_lookup_failure() -> None:
    async with httpx.AsyncClient(transport=httpx.MockTransport(lambda request: httpx.Response(200, content=b"not-json"))) as client:
        result = await lookup_configuration(
            client,
            CHATBOT_ID,
            Settings(_env_file=None, admin_config_url_template=URL_TEMPLATE),
        )

    assert result is None


async def test_network_failure_and_missing_url_template_fall_back() -> None:
    def fail_request(request: httpx.Request) -> httpx.Response:
        raise httpx.ConnectError("must never be returned to caller", request=request)

    async with httpx.AsyncClient(transport=httpx.MockTransport(fail_request)) as client:
        unavailable = await lookup_configuration(
            client,
            CHATBOT_ID,
            Settings(_env_file=None, admin_config_url_template=URL_TEMPLATE),
        )
        not_configured = await lookup_configuration(
            client,
            CHATBOT_ID,
            Settings(_env_file=None),
        )

    assert unavailable is None
    assert not_configured is None


async def test_url_template_must_include_the_chatbot_uuid() -> None:
    async with httpx.AsyncClient(transport=httpx.MockTransport(lambda request: httpx.Response(200, json={}))) as client:
        result = await lookup_configuration(
            client,
            CHATBOT_ID,
            Settings(
                _env_file=None,
                admin_config_url_template="https://admin.example/configuration",
            ),
        )

    assert result is None


async def test_timeout_is_bounded_by_two_second_overall_deadline() -> None:
    async def slow_handler(request: httpx.Request) -> httpx.Response:
        await asyncio.sleep(5)
        return httpx.Response(200, json={})

    async with httpx.AsyncClient(transport=httpx.MockTransport(slow_handler)) as client:
        started = asyncio.get_running_loop().time()
        result = await lookup_configuration(
            client,
            CHATBOT_ID,
            Settings(_env_file=None, admin_config_url_template=URL_TEMPLATE),
        )
        elapsed = asyncio.get_running_loop().time() - started

    assert result is None
    assert 1.8 <= elapsed < 2.5


async def test_cancellation_is_propagated_without_fallback_work() -> None:
    started = asyncio.Event()

    async def waiting_handler(request: httpx.Request) -> httpx.Response:
        started.set()
        await asyncio.Event().wait()
        return httpx.Response(200, json={})

    async with httpx.AsyncClient(transport=httpx.MockTransport(waiting_handler)) as client:
        task = asyncio.create_task(
            lookup_configuration(
                client,
                CHATBOT_ID,
                Settings(_env_file=None, admin_config_url_template=URL_TEMPLATE),
            )
        )
        await started.wait()
        task.cancel()
        with pytest.raises(asyncio.CancelledError):
            await task


@pytest.mark.parametrize(
    "template",
    [
        "not a URL/{chatbot_id}",
        "https://admin.example:bad/{chatbot_id}",
        "https://admin.example/chatbots/{missing}/configuration",
        "https://admin.example/chatbots/{chatbot_id.missing}/configuration",
    ],
)
async def test_invalid_operator_url_template_falls_back(template: str) -> None:
    async with httpx.AsyncClient(transport=httpx.MockTransport(lambda request: httpx.Response(200, json={}))) as client:
        result = await lookup_configuration(
            client,
            CHATBOT_ID,
            Settings(_env_file=None, admin_config_url_template=template),
        )

    assert result is None
