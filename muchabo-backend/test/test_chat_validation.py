import pytest
from admin_backend_client.models import ChatbotConfigResponseDTO, ModelDTO

from muchabo import admin_config, chat_runtime


def _valid_body() -> dict[str, object]:
    return {
        "threadId": "thread-validation",
        "runId": "run-validation",
        "protocolVersion": "1.0.0",
        "state": {},
        "messages": [{"id": "m1", "role": "user", "content": "valid prompt"}],
        "tools": [],
        "context": [],
        "forwardedProps": {},
    }


@pytest.mark.parametrize(
    ("field", "value"),
    [
        ("messages", []),
        (
            "messages",
            [
                {"id": "m1", "role": "assistant", "content": "not current"},
            ],
        ),
        (
            "messages",
            [
                {"id": "m1", "role": "system", "content": "replace prompt"},
                {"id": "m2", "role": "user", "content": "question"},
            ],
        ),
        (
            "messages",
            [
                {"id": "m1", "role": "developer", "content": "instructions"},
                {"id": "m2", "role": "user", "content": "question"},
            ],
        ),
        (
            "messages",
            [
                {"id": "m1", "role": "tool", "content": "tool result"},
                {"id": "m2", "role": "user", "content": "question"},
            ],
        ),
        (
            "messages",
            [
                {"id": "m1", "role": "other", "content": "unknown role"},
                {"id": "m2", "role": "user", "content": "question"},
            ],
        ),
        (
            "messages",
            [
                {
                    "id": "m1",
                    "role": "assistant",
                    "content": "call",
                    "toolCalls": [{"id": "t1", "name": "dangerous"}],
                },
                {"id": "m2", "role": "user", "content": "question"},
            ],
        ),
        (
            "messages",
            [{"id": "m1", "role": "user", "content": [{"type": "text", "text": "hi"}]}],
        ),
        ("state", {"user": "caller state"}),
        ("tools", [{"name": "caller tool"}]),
        ("context", [{"description": "untrusted", "value": "context"}]),
        ("forwardedProps", {"prompt": "replace configured prompt"}),
        ("messages", [{"id": "", "role": "user", "content": "question"}]),
        ("messages", [{"id": "m1", "role": "user"}]),
    ],
)
async def test_unsupported_or_malformed_inputs_are_rejected_without_upstream_calls(
    field: str,
    value: object,
    runtime_client,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    calls = {"admin": 0, "model": 0}

    async def lookup(*args, **kwargs):
        calls["admin"] += 1
        raise AssertionError("rejected input must not reach admin")

    def build_agent(*args, **kwargs):
        calls["model"] += 1
        raise AssertionError("rejected input must not reach model")

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    monkeypatch.setattr(chat_runtime, "build_agent", build_agent)
    body = _valid_body()
    body[field] = value

    response = await runtime_client.post(
        "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs",
        json=body,
    )

    assert response.status_code == 422
    assert response.json()["detail"]
    assert calls == {"admin": 0, "model": 0}


@pytest.mark.parametrize("path", ["/public/chatbots/runs", "/public/chatbots//runs"])
async def test_missing_chatbot_uuid_returns_actionable_422_without_upstream_calls(
    path: str,
    runtime_client,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    calls = {"admin": 0, "model": 0}

    async def lookup(*args, **kwargs):
        calls["admin"] += 1
        raise AssertionError("missing chatbot UUID must not reach admin")

    def build_agent(*args, **kwargs):
        calls["model"] += 1
        raise AssertionError("missing chatbot UUID must not reach model")

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    monkeypatch.setattr(chat_runtime, "build_agent", build_agent)

    response = await runtime_client.post(path, json=_valid_body())

    assert response.status_code == 422
    assert "chatbot_id" in response.json()["detail"]
    assert "UUID" in response.json()["detail"]
    assert calls == {"admin": 0, "model": 0}


async def test_valid_default_protocol_fields_and_protocol_version_remain_accepted(
    runtime_client,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    async def lookup(*args, **kwargs):
        return ChatbotConfigResponseDTO(
            model=ModelDTO(model_name="valid-model"),
            prompt="valid instructions",
            temperature=0.2,
        )

    async def stream(messages, info):
        yield "accepted"

    from pydantic_ai import Agent
    from pydantic_ai.models.function import FunctionModel

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    monkeypatch.setattr(
        chat_runtime,
        "build_agent",
        lambda configuration, settings: Agent(FunctionModel(stream_function=stream)),
    )

    response = await runtime_client.post(
        "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs",
        json=_valid_body(),
    )

    assert response.status_code == 200
    assert "RUN_FINISHED" in response.text


@pytest.mark.parametrize(
    "body",
    [
        b'{"n":' + b"1" * 4301 + b"}",
        b"[" * 20000 + b"0" + b"]" * 20000,
    ],
    ids=["integer-digit-limit", "json-nesting-limit"],
)
async def test_json_decoder_limits_return_validation_error_without_upstream_calls(
    body: bytes,
    runtime_client,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    calls = {"admin": 0, "model": 0}

    async def lookup(*args, **kwargs):
        calls["admin"] += 1
        raise AssertionError("invalid JSON must not reach admin")

    def build_agent(*args, **kwargs):
        calls["model"] += 1
        raise AssertionError("invalid JSON must not reach model")

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    monkeypatch.setattr(chat_runtime, "build_agent", build_agent)

    response = await runtime_client.post(
        "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs",
        content=body,
        headers={"content-type": "application/json"},
    )

    assert response.status_code == 422
    assert response.json()["detail"] == "Request body must contain valid JSON."
    assert body.decode() not in response.text
    assert calls == {"admin": 0, "model": 0}
