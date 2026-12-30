import json
from collections.abc import AsyncIterator

import pytest
from admin_backend_client.models import ChatbotConfigResponseDTO, ModelDTO
from pydantic_ai import Agent
from pydantic_ai.messages import ModelMessage
from pydantic_ai.models.function import AgentInfo, FunctionModel

from muchabo import admin_config, chat_runtime


def _body(messages: list[dict[str, str]]) -> dict[str, object]:
    return {
        "threadId": "thread-history",
        "runId": "run-history",
        "protocolVersion": "1.0.0",
        "state": {},
        "messages": messages,
        "tools": [],
        "context": [],
        "forwardedProps": {},
    }


def _events(content: str) -> list[dict[str, object]]:
    return [json.loads(line.removeprefix("data: ")) for line in content.splitlines() if line.startswith("data: ")]


async def test_selected_configuration_and_ordered_history_are_request_scoped(
    runtime_client,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    observed: list[tuple[list[ModelMessage], AgentInfo]] = []

    async def lookup(*args, **kwargs):
        return ChatbotConfigResponseDTO(
            model=ModelDTO(model_name="selected-model"),
            prompt="Selected system instructions",
            temperature=0.65,
            tools=[],
        )

    async def stream(messages: list[ModelMessage], info: AgentInfo) -> AsyncIterator[str]:
        observed.append((messages, info))
        yield "reply"

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    monkeypatch.setattr(
        chat_runtime,
        "build_agent",
        lambda configuration, settings: Agent(FunctionModel(stream_function=stream)),
    )
    messages = [
        {"id": "u1", "role": "user", "content": "first question"},
        {"id": "a1", "role": "assistant", "content": "first answer"},
        {"id": "u2", "role": "user", "content": "follow-up"},
    ]

    response = await runtime_client.post(
        "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs",
        json=_body(messages),
    )

    assert response.status_code == 200
    assert any(event["type"] == "RUN_FINISHED" for event in _events(response.text))
    sent_text = str(observed[0][0])
    assert sent_text.index("first question") < sent_text.index("first answer")
    assert sent_text.index("first answer") < sent_text.index("follow-up")
    info = observed[0][1]
    assert info.instructions == "Selected system instructions"
    assert info.model_settings == {"temperature": 0.65}


async def test_empty_history_and_repeated_runs_do_not_reuse_messages(
    runtime_client,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    requests: list[list[ModelMessage]] = []

    async def lookup(*args, **kwargs):
        return ChatbotConfigResponseDTO(
            model=ModelDTO(model_name="selected-model"),
            prompt="Configured instructions",
            temperature=0.2,
        )

    async def stream(messages: list[ModelMessage], info: AgentInfo) -> AsyncIterator[str]:
        requests.append(messages)
        yield "reply"

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    monkeypatch.setattr(
        chat_runtime,
        "build_agent",
        lambda configuration, settings: Agent(FunctionModel(stream_function=stream)),
    )
    path = "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs"

    for run_id, text in (("run-1", "first run"), ("run-2", "second run")):
        body = _body([{"id": run_id, "role": "user", "content": text}])
        body["runId"] = run_id
        response = await runtime_client.post(path, json=body)
        assert response.status_code == 200

    assert len(requests) == 2
    assert "first run" in str(requests[0])
    assert "second run" not in str(requests[0])
    assert "second run" in str(requests[1])
    assert "first run" not in str(requests[1])
