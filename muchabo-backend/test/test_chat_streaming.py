import asyncio
import json
import socket
import threading
import time
from collections.abc import AsyncIterator
from threading import Thread

import httpx
import pytest
import uvicorn
from pydantic_ai import Agent
from pydantic_ai.messages import ModelMessage, UserPromptPart
from pydantic_ai.models.function import AgentInfo, FunctionModel

from muchabo import admin_config, chat_runtime
from muchabo.app import app
from muchabo.settings import Settings


def _body(message: str, run_id: str) -> dict[str, object]:
    return {
        "threadId": "thread-stream",
        "runId": run_id,
        "protocolVersion": "1.0.0",
        "state": {},
        "messages": [{"id": run_id, "role": "user", "content": message}],
        "tools": [],
        "context": [],
        "forwardedProps": {},
    }


async def _next_content(lines: AsyncIterator[str]) -> dict[str, object]:
    async for line in lines:
        if line.startswith("data: "):
            event = json.loads(line.removeprefix("data: "))
            if event.get("type") == "TEXT_MESSAGE_CONTENT":
                return event
    raise AssertionError("stream ended before assistant text")


async def _drain_events(lines: AsyncIterator[str]) -> list[dict[str, object]]:
    events: list[dict[str, object]] = []
    async for line in lines:
        if line.startswith("data: "):
            events.append(json.loads(line.removeprefix("data: ")))
    return events


async def test_loopback_streams_incrementally_ten_times_and_cancels_disconnect(
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    release_gate = threading.Event()
    release_disconnect = threading.Event()
    gate_started = threading.Event()
    disconnect_started = threading.Event()
    upstream_cancelled = threading.Event()
    model_messages: dict[str, list[ModelMessage]] = {}

    async def lookup(*args, **kwargs):
        return None

    async def stream(messages: list[ModelMessage], info: AgentInfo) -> AsyncIterator[str]:
        current = str(
            next(
                part.content
                for message in reversed(messages)
                if hasattr(message, "parts")
                for part in reversed(message.parts)
                if isinstance(part, UserPromptPart)
            )
        )
        model_messages[current] = messages
        if current == "gated stream":
            yield "first"
            gate_started.set()
            await asyncio.to_thread(release_gate.wait, 20)
            yield " second"
        elif current == "disconnect stream":
            try:
                yield "first"
                disconnect_started.set()
                await asyncio.to_thread(release_disconnect.wait, 20)
                yield " second"
            finally:
                upstream_cancelled.set()
        else:
            yield "quick response"

    monkeypatch.setattr(admin_config, "lookup_configuration", lookup)
    monkeypatch.setattr(
        chat_runtime,
        "build_agent",
        lambda configuration, runtime_settings: Agent(FunctionModel(stream_function=stream)),
    )
    monkeypatch.setattr("muchabo.app.settings", Settings(_env_file=None))

    with socket.socket() as reserved_socket:
        reserved_socket.bind(("127.0.0.1", 0))
        port = reserved_socket.getsockname()[1]

    server = uvicorn.Server(
        uvicorn.Config(
            app,
            host="127.0.0.1",
            port=port,
            log_level="critical",
            access_log=False,
        )
    )
    server_thread = Thread(target=server.run, daemon=True)
    server_thread.start()
    deadline = time.monotonic() + 10
    while not server.started and server_thread.is_alive() and time.monotonic() < deadline:
        await asyncio.sleep(0.01)
    assert server.started, "loopback ASGI server did not start"

    url = f"http://127.0.0.1:{port}/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs"
    try:
        async with httpx.AsyncClient(timeout=10) as client:
            async with client.stream("POST", url, json=_body("gated stream", "gated")) as response:
                assert response.status_code == 200
                first_started = time.monotonic()
                lines = response.aiter_lines()
                first = await _next_content(lines)
                assert first["delta"] == "first"
                assert time.monotonic() - first_started < 5
                assert await asyncio.to_thread(gate_started.wait, 5)
                release_gate.set()
                tail = await _drain_events(lines)
                assert any(event.get("type") == "TEXT_MESSAGE_CONTENT" and event.get("delta") == " second" for event in tail)
                assert any(event.get("type") == "RUN_FINISHED" for event in tail)

            first_text_times: list[float] = []
            for index in range(10):
                started_at = time.monotonic()
                async with client.stream("POST", url, json=_body("quick stream", f"quick-{index}")) as response:
                    assert response.status_code == 200
                    lines = response.aiter_lines()
                    first = await _next_content(lines)
                    first_text_times.append(time.monotonic() - started_at)
                    assert first["delta"] == "quick response"
                    events = await _drain_events(lines)
                    assert any(event.get("type") == "RUN_FINISHED" for event in events)
            assert sum(value < 5 for value in first_text_times) >= 9

            async with client.stream("POST", url, json=_body("disconnect stream", "disconnect")) as response:
                assert response.status_code == 200
                first = await _next_content(response.aiter_lines())
                assert first["delta"] == "first"

            assert await asyncio.to_thread(disconnect_started.wait, 5)
            assert await asyncio.to_thread(upstream_cancelled.wait, 5)

            async with client.stream("POST", url, json=_body("after disconnect", "after-disconnect")) as response:
                assert response.status_code == 200
                events = await _drain_events(response.aiter_lines())
                assert any(event.get("type") == "RUN_FINISHED" for event in events)

            resumed_messages = str(model_messages["after disconnect"])
            assert "after disconnect" in resumed_messages
            assert "disconnect stream" not in resumed_messages
            assert "first" not in resumed_messages
    finally:
        release_gate.set()
        release_disconnect.set()
        server.should_exit = True
        await asyncio.to_thread(server_thread.join, 10)
        assert not server_thread.is_alive()
