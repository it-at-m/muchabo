import json
from collections.abc import AsyncIterator

import pytest
from admin_backend_client.models import ChatbotConfigResponseDTO, ModelDTO
from pydantic_ai import Agent
from pydantic_ai.messages import ModelMessage
from pydantic_ai.models.function import AgentInfo, FunctionModel

from muchabo import admin_config, chat_runtime


def _request_body() -> dict[str, object]:
    return {
        "threadId": "thread-contract",
        "runId": "run-contract",
        "protocolVersion": "1.0.0",
        "state": {},
        "messages": [
            {"id": "m1", "role": "user", "content": "Hello there"},
        ],
        "tools": [],
        "context": [],
        "forwardedProps": {},
    }


def _events(response_text: str) -> list[dict[str, object]]:
    return [json.loads(line.removeprefix("data: ")) for line in response_text.splitlines() if line.startswith("data: ")]


@pytest.mark.parametrize(
    ("chatbot_id", "messages"),
    [
        ("not-a-uuid", [{"id": "m1", "role": "user", "content": "hello"}]),
        (
            "123e4567-e89b-12d3-a456-426614174000",
            [{"id": "m1", "role": "user", "content": ""}],
        ),
        (
            "123e4567-e89b-12d3-a456-426614174000",
            [{"id": "m1", "role": "user", "content": "   "}],
        ),
    ],
)
async def test_invalid_basic_requests_fail_before_upstream_calls(
    chatbot_id: str,
    messages: list[dict[str, object]],
    runtime_client,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    calls = {"admin": 0, "model": 0}

    async def lookup(*args, **kwargs):
        calls["admin"] += 1
        raise AssertionError("invalid input must not reach admin")

    def build_agent(*args, **kwargs) -> Agent[None, str]:
        calls["model"] += 1
        raise AssertionError("invalid input must not reach model")

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    monkeypatch.setattr(chat_runtime, "build_agent", build_agent)
    body = _request_body()
    body["messages"] = messages

    response = await runtime_client.post(f"/public/chatbots/{chatbot_id}/runs", json=body)

    assert response.status_code == 422
    assert response.json()["detail"]
    assert calls == {"admin": 0, "model": 0}


async def test_valid_request_streams_ag_ui_contract_and_metadata(
    runtime_client,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    async def lookup(*args, **kwargs):
        return ChatbotConfigResponseDTO(
            model=ModelDTO(model_name="admin-model"),
            prompt="Keep replies short.",
            temperature=0.4,
        )

    async def stream(messages: list[ModelMessage], info: AgentInfo) -> AsyncIterator[str]:
        yield "Hello"
        yield " world"

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    monkeypatch.setattr(
        chat_runtime,
        "build_agent",
        lambda configuration, settings: Agent(FunctionModel(stream_function=stream)),
    )

    response = await runtime_client.post(
        "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs",
        json=_request_body(),
        headers={"accept": "text/event-stream"},
    )

    assert response.status_code == 200
    assert response.headers["content-type"].startswith("text/event-stream")
    events = _events(response.text)
    assert [event["type"] for event in events] == [
        "RUN_STARTED",
        "TEXT_MESSAGE_START",
        "TEXT_MESSAGE_CONTENT",
        "TEXT_MESSAGE_CONTENT",
        "TEXT_MESSAGE_END",
        "RUN_FINISHED",
    ], events
    assert events[0]["threadId"] == "thread-contract"
    assert events[0]["runId"] == "run-contract"
    assert events[-1]["threadId"] == "thread-contract"
    assert events[-1]["runId"] == "run-contract"


async def test_invalid_uuid_route_is_actionable_422(
    runtime_client,
) -> None:
    response = await runtime_client.post("/public/chatbots/not-a-uuid/runs", json=_request_body())

    assert response.status_code == 422
    assert "UUID" in response.text or "chatbot" in response.text.lower()
