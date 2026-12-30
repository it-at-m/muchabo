from collections.abc import AsyncGenerator
from contextlib import asynccontextmanager

from truststore import inject_into_ssl

inject_into_ssl()  # Inject the system trust store into Python's SSL context so that requests to the admin API succeed with a valid certificate.

from admin_backend_client.api import ChatbotConfigControllerApi
from admin_backend_client.api_client import ApiClient
from admin_backend_client.configuration import Configuration
from fastapi import FastAPI, HTTPException, Request
from pydantic_ai import Agent
from starlette.responses import Response

from . import admin_config, chat_runtime
from .agent_config import effective_configuration
from .chat_input import ChatInputError, parse_chat_input
from .settings import settings


@asynccontextmanager
async def lifespan(application: FastAPI) -> AsyncGenerator[None, None]:
    application.state.settings = settings
    admin_base_url = settings.admin_base_url
    if admin_base_url is None or not admin_base_url.strip():
        application.state.admin_config_api = None
        yield
        return

    client_configuration = Configuration(host=admin_base_url.strip().rstrip("/"))
    async with ApiClient(client_configuration) as generated_admin_client:
        application.state.admin_config_api = ChatbotConfigControllerApi(generated_admin_client)
        yield


app = FastAPI(title=settings.app_name, lifespan=lifespan)


@app.post("/public/chatbots/runs")
@app.post("/public/chatbots//runs")
async def public_chatbot_run_missing_id(request: Request) -> Response:
    request.state.auth_context = "anonymous"
    raise HTTPException(
        status_code=422,
        detail="chatbot_id is required; include a valid UUID in the public chat URL.",
    )


@app.post("/public/chatbots/{chatbot_id}/runs")
async def public_chatbot_run(chatbot_id: str, request: Request) -> Response:
    request.state.auth_context = "anonymous"
    try:
        chat_input = parse_chat_input(chatbot_id, await request.body())
    except ChatInputError as error:
        raise HTTPException(status_code=422, detail=str(error)) from error

    runtime_settings = request.app.state.settings
    admin_configuration = await admin_config.lookup_configuration(
        request.app.state.admin_config_api,
        chat_input.chatbot_id,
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
