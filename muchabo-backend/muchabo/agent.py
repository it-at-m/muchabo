"""Request-local native execution, anonymous dependencies and terminal sanitization."""

from collections.abc import AsyncGenerator
from contextlib import aclosing
from dataclasses import dataclass
from time import monotonic
from typing import Any, Literal, cast
from uuid import uuid4

from ag_ui.core import BaseEvent, EventType, RunErrorEvent
from langfuse import propagate_attributes
from opentelemetry.trace import StatusCode
from pydantic_ai import Agent, RunCancelled, RunContext, RunTimedOut
from pydantic_ai.capabilities import AbstractCapability, Instrumentation
from pydantic_ai.exceptions import (
    ModelAPIError,
    ModelConnectionError,
    ModelHTTPError,
    ModelTimeoutError,
)
from pydantic_ai.models.openai import OpenAIChatModel
from pydantic_ai.providers.litellm import LiteLLMProvider
from pydantic_ai.run import AgentRunResult
from pydantic_ai.ui.ag_ui import AGUIAdapter
from starlette.requests import Request
from starlette.responses import StreamingResponse

from . import telemetry
from .bot_spec import BotSpec

RUN_TIMEOUT = 30


@dataclass(frozen=True, kw_only=True)
class CallerContext:
    """Server-set public identity; caller correlation inputs confer no permissions."""

    request_id: str
    conversation_id: str
    session_id: str
    access_policy: Literal["anonymous"] = "anonymous"
    user_id: None = None
    tenant: Literal["public"] = "public"
    roles: tuple[()] = ()


@dataclass
class FailureDetails(AbstractCapability[CallerContext]):
    """Capture safe categories before the native adapter sanitizes run errors."""

    reason: telemetry.DiagnosticReason | None = None
    upstream_status: int | None = None

    async def on_run_error(self, ctx: RunContext[CallerContext], *, error: BaseException) -> AgentRunResult[Any]:
        if isinstance(error, ModelHTTPError):
            self.reason = "agent_model_http_error"
            self.upstream_status = error.status_code
        elif isinstance(error, ModelTimeoutError):
            self.reason = "agent_model_timeout"
        elif isinstance(error, ModelConnectionError):
            self.reason = "agent_model_connection_error"
        elif isinstance(error, ModelAPIError):
            self.reason = "agent_model_api_error"
        elif isinstance(error, Exception) and not isinstance(error, RunCancelled):
            self.reason = "agent_execution_error"
        raise error


def failure(code: Literal["RUN_FAILED", "RUN_TIMEOUT"]) -> RunErrorEvent:
    """Create a fresh protocol error with fixed public text and no native payload."""
    return RunErrorEvent(
        code=code,
        message={
            "RUN_FAILED": "The agent could not complete your request. Please try again.",
            "RUN_TIMEOUT": "The agent took too long to respond. Please try again.",
        }[code],
    )


async def reply(request: Request, spec: BotSpec, context: CallerContext) -> StreamingResponse:
    """Prepare native AG-UI encoding while execution resources live inside body consumption."""
    state = request.app.state
    model_alias = cast(str, spec.agent.model)
    model = OpenAIChatModel(model_alias, provider=LiteLLMProvider(openai_client=state.gateway))
    failure_details = FailureDetails()
    agent: Agent[CallerContext, str] = Agent.from_spec(
        spec.agent,
        model=model,
        name=spec.bot_id,
        deps_type=CallerContext,
        retries=0,
        model_settings={"request_timeout": 25},
        capabilities=[Instrumentation(settings=state.instrumentation), failure_details],
    )
    adapter = await AGUIAdapter[CallerContext, str].from_request(request, agent=agent)
    attributes = {
        "bot_id": spec.bot_id,
        "bot_version": spec.version,
        "model_alias": model_alias,
        "request_id": context.request_id,
        "conversation_id": context.conversation_id,
        "session_id": context.session_id,
    }

    async def on_cancel(cancelled: RunCancelled) -> AsyncGenerator[BaseEvent]:
        if isinstance(cancelled, RunTimedOut):
            yield failure("RUN_TIMEOUT")

    async def consume() -> AsyncGenerator[BaseEvent]:
        state.active_streams += 1
        state.streams_drained.clear()
        started = monotonic()
        terminal = False
        outcome: telemetry.DiagnosticCode = "RUN_CANCELLED"
        try:
            tracer = state.provider.get_tracer("muchabo.runtime")
            with (
                propagate_attributes(session_id=context.session_id, version=spec.version, metadata=attributes, as_baggage=False),
                tracer.start_as_current_span(
                    "agent_request", attributes=attributes, record_exception=False, set_status_on_exception=False
                ) as span,
            ):
                try:
                    async with agent:
                        stream = cast(
                            AsyncGenerator[BaseEvent],
                            adapter.run_stream(
                                deps=context,
                                metadata=attributes,
                                run_id=str(uuid4()),
                                conversation_id=context.conversation_id,
                                timeout=RUN_TIMEOUT,
                                infer_name=False,
                                on_cancel=on_cancel,
                            ),
                        )
                        async with aclosing(stream):
                            async for event in stream:
                                if terminal:
                                    continue
                                if event.type == EventType.RUN_ERROR:
                                    code = (
                                        "RUN_TIMEOUT" if isinstance(event, RunErrorEvent) and event.code == "RUN_TIMEOUT" else "RUN_FAILED"
                                    )
                                    outcome = code
                                    terminal = True
                                    span.set_status(StatusCode.ERROR)
                                    yield failure(code)
                                else:
                                    if event.type == EventType.RUN_FINISHED:
                                        terminal = True
                                        outcome = "RUN_FINISHED"
                                    yield event
                except Exception:
                    failure_details.reason = failure_details.reason or "agent_execution_error"
                    span.set_status(StatusCode.ERROR)
                    if not terminal:
                        outcome = "RUN_FAILED"
                        terminal = True
                        yield failure("RUN_FAILED")
                finally:
                    span.set_attribute("event_code", outcome)
                    span.set_attribute("duration_ms", (monotonic() - started) * 1000)
        finally:
            telemetry.diagnostic(
                outcome,
                attributes,
                (monotonic() - started) * 1000,
                reason=failure_details.reason,
                upstream_status=failure_details.upstream_status,
            )
            state.active_streams -= 1
            if state.active_streams == 0:
                state.streams_drained.set()

    stream = consume()
    request.state.agent_stream = stream
    response = adapter.streaming_response(stream)
    response.headers["X-Request-ID"] = context.request_id
    response.headers["Cache-Control"] = "no-store"
    return response
