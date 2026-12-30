import asyncio
import json
from collections.abc import AsyncIterator

import httpx
import pytest
from admin_backend_client.api import ChatbotConfigControllerApi
from admin_backend_client.api_client import ApiClient
from admin_backend_client.configuration import Configuration
from admin_backend_client.models import ChatbotConfigResponseDTO, ModelDTO
from pydantic_ai import Agent
from pydantic_ai.messages import ModelMessage
from pydantic_ai.models.function import AgentInfo, FunctionModel

from muchabo import admin_config, chat_runtime
from muchabo.agent_config import DEFAULT_PROMPT, effective_configuration
from muchabo.settings import Settings


def _body() -> dict[str, object]:
    return {
        "threadId": "thread-fallback",
        "runId": "run-fallback",
        "protocolVersion": "1.0.0",
        "state": {},
        "messages": [{"id": "m1", "role": "user", "content": "help me"}],
        "tools": [],
        "context": [],
        "forwardedProps": {},
    }


def _events(response_text: str) -> list[dict[str, object]]:
    return [json.loads(line.removeprefix("data: ")) for line in response_text.splitlines() if line.startswith("data: ")]


def _admin_api(handler: httpx.AsyncBaseTransport) -> tuple[ApiClient, ChatbotConfigControllerApi]:
    client = ApiClient(Configuration(host="https://admin.example"))
    client.rest_client.pool_manager = httpx.AsyncClient(transport=handler)
    return client, ChatbotConfigControllerApi(client)


@pytest.mark.parametrize(
    "invalid_admin_configuration",
    [
        None,
        ChatbotConfigResponseDTO(),
        ChatbotConfigResponseDTO(model=ModelDTO(model_name=""), prompt="x", temperature=0.2),
        ChatbotConfigResponseDTO(model=ModelDTO(model_name="m"), prompt=None, temperature=0.2),
        ChatbotConfigResponseDTO(model=ModelDTO(model_name="m"), prompt="x", temperature=None),
        ChatbotConfigResponseDTO(model=ModelDTO(model_name="m"), prompt="x", temperature=float("inf")),
        ChatbotConfigResponseDTO(model=ModelDTO(model_name="m"), prompt="x", temperature=float("nan")),
        ChatbotConfigResponseDTO(model=ModelDTO(model_name="m"), prompt="x", temperature=10**10000),
    ],
)
def test_invalid_admin_values_use_the_shared_default(
    invalid_admin_configuration: ChatbotConfigResponseDTO | None,
) -> None:
    configuration = effective_configuration(invalid_admin_configuration, "deployed-default")

    assert configuration.source == "default"
    assert configuration.configuration.model is not None
    assert configuration.configuration.model.model_name == "deployed-default"
    assert configuration.configuration.prompt == DEFAULT_PROMPT
    assert configuration.configuration.temperature == 0.2


def test_valid_admin_configuration_accepts_an_empty_prompt() -> None:
    configuration = effective_configuration(
        ChatbotConfigResponseDTO.from_dict(
            {
                "model": {"modelName": "admin-model"},
                "prompt": "",
                "temperature": 0.5,
                "tools": [{"name": "ignored"}],
                "version": "ignored",
            }
        ),
        "deployed-default",
    )

    assert configuration.source == "admin"
    assert configuration.configuration.model is not None
    assert configuration.configuration.model.model_name == "admin-model"
    assert configuration.configuration.prompt == ""
    assert configuration.configuration.temperature == 0.5


def test_admin_integer_temperature_is_normalized_in_the_generated_configuration() -> None:
    configuration = effective_configuration(
        ChatbotConfigResponseDTO(
            model=ModelDTO(model_name="admin-model"),
            prompt="Admin prompt",
            temperature=1,
        ),
        "deployed-default",
    )

    assert configuration.configuration.temperature == 1.0
    assert isinstance(configuration.configuration.temperature, float)


async def test_fallback_notice_precedes_text_and_uses_fixed_settings(
    runtime_client,
    application,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    observed: list[tuple[list[ModelMessage], AgentInfo]] = []

    async def lookup(*args, **kwargs):
        return None

    async def stream(messages: list[ModelMessage], info: AgentInfo) -> AsyncIterator[str]:
        observed.append((messages, info))
        yield "fallback response"

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    monkeypatch.setattr(
        chat_runtime,
        "build_agent",
        lambda configuration, settings: Agent(FunctionModel(stream_function=stream)),
    )
    application.state.settings = Settings(
        _env_file=None,
        default_model="deployed-default",
    )

    response = await runtime_client.post(
        "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs",
        json=_body(),
    )

    events = _events(response.text)
    names = [event["type"] for event in events]
    started_index = names.index("RUN_STARTED")
    fallback_index = next(
        index for index, event in enumerate(events) if event["type"] == "CUSTOM" and event.get("name") == "configuration_fallback"
    )
    text_index = names.index("TEXT_MESSAGE_CONTENT")
    assert started_index < fallback_index < text_index
    assert events[fallback_index]["value"] == {"message": "The default agent configuration is being used."}
    assert observed[0][1].instructions == DEFAULT_PROMPT
    assert observed[0][1].model_settings == {"temperature": 0.2}


async def test_usable_admin_configuration_has_no_fallback_notice(
    runtime_client,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    async def lookup(*args, **kwargs):
        return ChatbotConfigResponseDTO(
            model=ModelDTO(model_name="admin-model"),
            prompt="Admin prompt",
            temperature=0.3,
        )

    async def stream(messages: list[ModelMessage], info: AgentInfo) -> AsyncIterator[str]:
        yield "admin response"

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    monkeypatch.setattr(
        chat_runtime,
        "build_agent",
        lambda configuration, settings: Agent(FunctionModel(stream_function=stream)),
    )

    response = await runtime_client.post(
        "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs",
        json=_body(),
    )

    events = _events(response.text)
    assert not any(event.get("name") == "configuration_fallback" for event in events)
    assert events[-1]["type"] == "RUN_FINISHED"


async def test_missing_default_model_is_signaled_then_fails_safely(
    runtime_client,
    application,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    async def lookup(*args, **kwargs):
        return None

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    application.state.settings = Settings(_env_file=None)

    response = await runtime_client.post(
        "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs",
        json=_body(),
    )

    events = _events(response.text)
    assert events[0]["type"] == "RUN_STARTED"
    assert events[1]["name"] == "configuration_fallback"
    assert events[-1]["type"] == "RUN_ERROR"
    assert "model" not in response.text.lower()


@pytest.mark.parametrize(
    "failure",
    [
        "unavailable",
        "timeout",
        "404",
        "401",
        "403",
        "malformed-json",
        "unknown-charset",
        "invalid-fields",
        "malformed-tools",
    ],
)
async def test_generated_admin_lookup_failures_fall_back_before_text(
    failure: str,
    runtime_client,
    application,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    secret = "admin-internal-error-must-not-leak"

    async def handler(request: httpx.Request) -> httpx.Response:
        if failure == "unavailable":
            raise httpx.ConnectError(secret, request=request)
        if failure == "timeout":
            await asyncio.sleep(3)
            return httpx.Response(200, json={})
        if failure in {"404", "401", "403"}:
            return httpx.Response(int(failure), json={"message": secret})
        if failure == "malformed-json":
            return httpx.Response(200, content=b"not-json", headers={"content-type": "application/json"})
        if failure == "unknown-charset":
            return httpx.Response(
                200,
                content=b"{}",
                headers={"content-type": "application/json; charset=unknown-charset"},
            )
        if failure == "invalid-fields":
            return httpx.Response(
                200,
                json={"model": {"modelName": ""}, "prompt": "invalid", "temperature": 0.2},
            )
        return httpx.Response(
            200,
            json={
                "model": {"modelName": "admin-model"},
                "prompt": "Admin prompt",
                "temperature": 0.3,
                "tools": 7,
            },
        )

    api_client, admin_api = _admin_api(httpx.MockTransport(handler))
    application.state.admin_config_api = admin_api
    application.state.settings = Settings(_env_file=None, default_model="deployed-default")

    async def stream(messages: list[ModelMessage], info: AgentInfo) -> AsyncIterator[str]:
        yield "fallback response"

    monkeypatch.setattr(
        chat_runtime,
        "build_agent",
        lambda configuration, settings: Agent(FunctionModel(stream_function=stream)),
    )

    try:
        response = await runtime_client.post(
            "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs",
            json=_body(),
        )
    finally:
        await api_client.close()

    events = _events(response.text)
    fallback_index = next(index for index, event in enumerate(events) if event.get("name") == "configuration_fallback")
    text_index = next(index for index, event in enumerate(events) if event["type"] == "TEXT_MESSAGE_CONTENT")
    assert fallback_index < text_index
    assert events[fallback_index]["value"] == {"message": "The default agent configuration is being used."}
    assert events[-1]["type"] == "RUN_FINISHED"
    assert secret not in response.text
