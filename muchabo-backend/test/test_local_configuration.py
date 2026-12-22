import json

import httpx2
import pytest

from muchabo import admin_config, chat_runtime
from muchabo.settings import Settings


def _events(text: str) -> list[dict[str, object]]:
    return [json.loads(line.removeprefix("data: ")) for line in text.splitlines() if line.startswith("data: ")]


async def test_local_env_settings_configure_provider_without_disclosing_credentials(
    tmp_path,
    runtime_client,
    application,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    secret = "local-only-test-secret"
    env_file = tmp_path / ".env"
    env_file.write_text(
        "\n".join(
            [
                "MUCHABO_MODEL_BASE_URL=https://local-provider.example/v1",
                "MUCHABO_DEFAULT_MODEL=local-default-model",
                f"MUCHABO_MODEL_API_KEY={secret}",
                "MUCHABO_ADMIN_CONFIG_URL_TEMPLATE=http://127.0.0.1:9/chatbots/{chatbot_id}/configuration",
            ]
        ),
        encoding="utf-8",
    )
    configured = Settings(_env_file=env_file)
    provider_request: dict[str, object] = {}

    def provider_handler(request: httpx2.Request) -> httpx2.Response:
        provider_request["url"] = str(request.url)
        provider_request["headers"] = dict(request.headers)
        provider_request["body"] = json.loads(request.content)
        event = {
            "id": "chatcmpl-local-test",
            "object": "chat.completion.chunk",
            "created": 1,
            "model": "local-default-model",
            "choices": [
                {
                    "index": 0,
                    "delta": {"content": "safe local response"},
                    "finish_reason": None,
                }
            ],
        }
        finish = {
            "id": "chatcmpl-local-test",
            "object": "chat.completion.chunk",
            "created": 1,
            "model": "local-default-model",
            "choices": [{"index": 0, "delta": {}, "finish_reason": "stop"}],
        }
        return httpx2.Response(
            200,
            headers={"content-type": "text/event-stream"},
            content=f"data: {json.dumps(event)}\n\ndata: {json.dumps(finish)}\n\ndata: [DONE]\n\n",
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
        return None

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    application.state.settings = configured

    try:
        response = await runtime_client.post(
            "/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs",
            json={
                "threadId": "local-thread",
                "runId": "local-run",
                "protocolVersion": "1.0.0",
                "state": {},
                "messages": [
                    {
                        "id": "m1",
                        "role": "user",
                        "content": "Say hello safely.",
                    }
                ],
                "tools": [],
                "context": [],
                "forwardedProps": {},
            },
        )
    finally:
        await model_client.aclose()

    events = _events(response.text)
    assert any(event["type"] == "RUN_FINISHED" for event in events)
    assert any(event.get("name") == "configuration_fallback" for event in events)
    assert provider_request["url"] == "https://local-provider.example/v1/chat/completions"
    headers = provider_request["headers"]
    payload = provider_request["body"]
    assert isinstance(headers, dict)
    assert isinstance(payload, dict)
    assert headers["authorization"] == f"Bearer {secret}"
    assert payload["model"] == "local-default-model"
    assert secret not in response.text
    assert "safe local response" in response.text
