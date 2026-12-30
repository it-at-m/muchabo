import json
import logging

import httpx2
import pytest
from admin_backend_client.models import ChatbotConfigResponseDTO, ModelDTO

from muchabo import admin_config, chat_runtime
from muchabo.settings import Settings


def _body() -> dict[str, object]:
    return {
        "threadId": "thread-failure",
        "runId": "run-failure",
        "protocolVersion": "1.0.0",
        "state": {},
        "messages": [{"id": "m1", "role": "user", "content": "generate"}],
        "tools": [],
        "context": [],
        "forwardedProps": {},
    }


def _events(text: str) -> list[dict[str, object]]:
    return [json.loads(line.removeprefix("data: ")) for line in text.splitlines() if line.startswith("data: ")]


def _sse_chunk(content: str | None, finish_reason: str | None) -> str:
    delta = {"content": content} if content is not None else {}
    event = {
        "id": "chatcmpl-failure-test",
        "object": "chat.completion.chunk",
        "created": 1,
        "model": "failure-model",
        "choices": [{"index": 0, "delta": delta, "finish_reason": finish_reason}],
    }
    return f"data: {json.dumps(event)}\n\n"


@pytest.mark.parametrize(
    ("provider_response", "partial_text"),
    [
        (
            httpx2.Response(
                500,
                json={"error": {"message": "provider body has secret-test-token"}},
            ),
            False,
        ),
        (
            httpx2.Response(
                200,
                headers={"content-type": "text/event-stream"},
                content=(_sse_chunk("partial answer", None) + "data: secret-test-token invalid-json\n\n" + "data: [DONE]\n\n"),
            ),
            True,
        ),
        (
            httpx2.Response(
                200,
                headers={"content-type": "text/event-stream"},
                content=_sse_chunk("partial answer", None) + "data: [DONE]\n\n",
            ),
            True,
        ),
        (
            httpx2.Response(
                200,
                headers={"content-type": "text/event-stream"},
                content=(_sse_chunk("partial answer", None) + _sse_chunk(None, "length") + "data: [DONE]\n\n"),
            ),
            True,
        ),
    ],
    ids=["before-text", "partial-provider-error", "missing-finish", "length-truncated"],
)
async def test_provider_failures_are_terminal_and_sanitized(
    provider_response: httpx2.Response,
    partial_text: bool,
    runtime_client,
    application,
    monkeypatch: pytest.MonkeyPatch,
    caplog: pytest.LogCaptureFixture,
) -> None:
    caplog.set_level(logging.DEBUG)
    model_client = httpx2.AsyncClient(transport=httpx2.MockTransport(lambda request: provider_response))
    original_provider = chat_runtime.OpenAIProvider
    monkeypatch.setattr(
        chat_runtime,
        "OpenAIProvider",
        lambda **kwargs: original_provider(
            base_url=kwargs["base_url"],
            api_key=kwargs["api_key"],
            http_client=model_client,
        ),
    )

    async def lookup(*args, **kwargs):
        return ChatbotConfigResponseDTO(
            model=ModelDTO(model_name="failure-model"),
            prompt="Failure test instructions",
            temperature=0.1,
        )

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    application.state.settings = Settings(
        _env_file=None,
        model_base_url="https://provider.example/v1",
        model_api_key="secret-test-token",
    )

    try:
        response = await runtime_client.post(
            "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs",
            json=_body(),
        )
    finally:
        await model_client.aclose()

    events = _events(response.text)
    assert any(event["type"] == "RUN_ERROR" for event in events)
    assert not any(event["type"] == "RUN_FINISHED" for event in events)
    error = next(event for event in events if event["type"] == "RUN_ERROR")
    assert error["message"] == "The response could not be generated. Please try again."
    text = "".join(str(event.get("delta", "")) for event in events if event["type"] == "TEXT_MESSAGE_CONTENT")
    assert bool(text) is partial_text
    for sensitive in ("secret-test-token", "provider body", "invalid-json", "Traceback"):
        assert sensitive not in response.text
        assert sensitive not in caplog.text
