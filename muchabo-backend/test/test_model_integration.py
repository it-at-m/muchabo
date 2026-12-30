import json

import httpx2
import pytest
from admin_backend_client.models import ChatbotConfigResponseDTO, ModelDTO

from muchabo import admin_config, chat_runtime
from muchabo.settings import Settings


def _events(response_text: str) -> list[dict[str, object]]:
    return [json.loads(line.removeprefix("data: ")) for line in response_text.splitlines() if line.startswith("data: ")]


def _request_body() -> dict[str, object]:
    return {
        "threadId": "thread-integration",
        "runId": "run-integration",
        "protocolVersion": "1.0.0",
        "state": {},
        "messages": [{"id": "m1", "role": "user", "content": "Hello"}],
        "tools": [],
        "context": [],
        "forwardedProps": {},
    }


async def test_configured_openai_compatible_provider_streams_to_ag_ui(
    runtime_client,
    application,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    provider_request: dict[str, object] = {}
    model_client: httpx2.AsyncClient

    def provider_handler(request: httpx2.Request) -> httpx2.Response:
        provider_request["url"] = str(request.url)
        provider_request["headers"] = dict(request.headers)
        provider_request["body"] = json.loads(request.content)
        stream = "".join(
            [
                'data: {"id":"chatcmpl-test","object":"chat.completion.chunk",'
                + '"created":1,"model":"selected-model","choices":[{"index":0,'
                + '"delta":{"role":"assistant","content":"provider "},"finish_reason":null}]}\n\n',
                'data: {"id":"chatcmpl-test","object":"chat.completion.chunk",'
                + '"created":1,"model":"selected-model","choices":[{"index":0,'
                + '"delta":{"content":"stream"},"finish_reason":null}]}\n\n',
                'data: {"id":"chatcmpl-test","object":"chat.completion.chunk",'
                + '"created":1,"model":"selected-model","choices":[{"index":0,'
                + '"delta":{},"finish_reason":"stop"}]}\n\n',
                "data: [DONE]\n\n",
            ]
        )
        return httpx2.Response(
            200,
            headers={"content-type": "text/event-stream"},
            content=stream,
        )

    model_client = httpx2.AsyncClient(transport=httpx2.MockTransport(provider_handler))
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
        return _admin_configuration()

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    application.state.settings = Settings(
        _env_file=None,
        model_base_url="https://provider.example/v1",
        default_model="default-model",
        model_api_key="controlled-test-key",
    )

    try:
        response = await runtime_client.post(
            "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs",
            json=_request_body(),
        )
    finally:
        await model_client.aclose()

    assert response.status_code == 200
    events = _events(response.text)
    assert any(event["type"] == "RUN_FINISHED" for event in events)
    content = "".join(str(event.get("delta", "")) for event in events if event["type"] == "TEXT_MESSAGE_CONTENT")
    assert content == "provider stream"
    payload = provider_request["body"]
    headers = provider_request["headers"]
    assert isinstance(payload, dict)
    assert isinstance(headers, dict)
    assert payload["model"] == "selected-model"
    assert payload["temperature"] == 0.65
    messages = payload["messages"]
    assert isinstance(messages, list)
    assert any(isinstance(message, dict) and message.get("content") == "Provider instructions" for message in messages)
    assert headers["authorization"] == "Bearer controlled-test-key"


def _admin_configuration() -> ChatbotConfigResponseDTO:
    return ChatbotConfigResponseDTO(
        model=ModelDTO(model_name="selected-model"),
        prompt="Provider instructions",
        temperature=0.65,
    )
