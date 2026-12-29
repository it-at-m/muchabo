from collections.abc import AsyncGenerator
from contextlib import asynccontextmanager

from truststore import inject_into_ssl

inject_into_ssl()  # Inject the system trust store into Python's SSL context so that requests to the admin API succeed with a valid certificate.

import httpx
from fastapi import FastAPI, HTTPException, Request
from pydantic_ai import Agent
from starlette.responses import Response

from . import admin_config, chat_runtime
from .agent_config import effective_configuration
from .chat_input import ChatInputError, parse_chat_input
from .settings import settings


@asynccontextmanager
async def lifespan(application: FastAPI) -> AsyncGenerator[None, None]:
    async with httpx.AsyncClient(
        timeout=httpx.Timeout(1.5, connect=0.5),
        follow_redirects=False,
    ) as admin_http_client:
        application.state.admin_http_client = admin_http_client
        application.state.settings = settings
        yield


app = FastAPI(title=settings.app_name, lifespan=lifespan)


@app.post("/public/chatbots/{chatbot_id}/runs")
async def public_chatbot_run(chatbot_id: str, request: Request) -> Response:
    request.state.auth_context = "anonymous"
    try:
        chat_input = parse_chat_input(chatbot_id, await request.body())
    except ChatInputError as error:
        raise HTTPException(status_code=422, detail=str(error)) from error

    runtime_settings = request.app.state.settings
    admin_configuration = await admin_config.lookup_configuration(
        request.app.state.admin_http_client,
        chat_input.chatbot_id,
        runtime_settings,
    )
    configuration = effective_configuration(
        admin_configuration,
        runtime_settings.default_model,
    )
    try:
        agent = chat_runtime.build_agent(configuration, runtime_settings)
    except Exception:
        # Model setup failures are reported by the stream without leaking SDK details.
        agent = Agent()
    return chat_runtime.streaming_response(chat_input, configuration, agent)


@app.get("/api/healthz")
async def healthz() -> dict[str, str]:
    return {"status": "ok"}


@app.get("/")
async def root() -> dict[str, str]:
    return {"message": "muchabo backend is running"}
