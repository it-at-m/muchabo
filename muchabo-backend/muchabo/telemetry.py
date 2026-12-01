"""Owned native tracing lifecycle and content-free structured diagnostics."""

import asyncio
import hashlib
import hmac
import json
import logging
import os
from typing import Literal
from uuid import UUID

from langfuse import Langfuse
from langfuse.types import MaskOtelSpansParams, MaskOtelSpansResult, OtelSpanPatch
from opentelemetry.sdk.resources import Resource
from opentelemetry.sdk.trace import SpanLimits, TracerProvider
from pydantic import SecretStr
from pydantic_ai.models.instrumented import InstrumentationSettings

from .settings import Settings

DiagnosticCode = Literal[
    "RUN_FINISHED",
    "RUN_FAILED",
    "RUN_TIMEOUT",
    "RUN_CANCELLED",
    "BOT_UNAVAILABLE",
    "ACCESS_DENIED",
    "REQUEST_TOO_LARGE",
    "UNSUPPORTED_MEDIA_TYPE",
    "UNSUPPORTED_RESPONSE_TYPE",
    "INVALID_REQUEST",
    "INVALID_CONFIGURATION",
    "CONFIGURATION_UNAVAILABLE",
]
DiagnosticReason = Literal[
    "admin_http_error",
    "admin_timeout",
    "admin_network_error",
    "admin_invalid_response",
    "agent_model_http_error",
    "agent_model_timeout",
    "agent_model_connection_error",
    "agent_model_api_error",
    "agent_execution_error",
]
CORRELATION_FIELDS = frozenset({"request_id", "conversation_id", "session_id", "bot_id", "bot_version", "model_alias"})
ALLOWED_ATTRIBUTES = (
    frozenset(
        {
            "event_code",
            "duration_ms",
            "model_name",
            "gen_ai.request.model",
            "gen_ai.agent.name",
            "gen_ai.agent.call.id",
            "gen_ai.conversation.id",
            "gen_ai.operation.name",
            "gen_ai.usage.input_tokens",
            "gen_ai.usage.output_tokens",
            "gen_ai.usage.cache_read_tokens",
            "gen_ai.usage.cache_write_tokens",
            "gen_ai.aggregated_usage.input_tokens",
            "gen_ai.aggregated_usage.output_tokens",
            "gen_ai.aggregated_usage.cache_read_tokens",
            "gen_ai.aggregated_usage.cache_write_tokens",
            "langfuse.session.id",
            "langfuse.trace.name",
            "langfuse.version",
            "metadata",
        }
    )
    | CORRELATION_FIELDS
    | frozenset(prefix + key for prefix in ("langfuse.trace.metadata.", "langfuse.observation.metadata.") for key in CORRELATION_FIELDS)
)
logger = logging.getLogger("muchabo.runtime")


def trace_correlation_id(thread_id: str, key: SecretStr) -> str:
    """Return a stable pseudonym for a validated thread UUID without exporting it."""
    canonical_thread_id = str(UUID(thread_id))
    message = b"muchabo:trace-correlation:v1:" + canonical_thread_id.encode("ascii")
    return hmac.new(bytes.fromhex(key.get_secret_value()), message, hashlib.sha256).hexdigest()


def mask_spans(*, params: MaskOtelSpansParams) -> MaskOtelSpansResult:
    """Drop non-allowlisted native attributes before the Langfuse exporter emits them."""
    return MaskOtelSpansResult(
        span_patches={
            identifier: OtelSpanPatch(delete_attributes=tuple(key for key in span.attributes if key not in ALLOWED_ATTRIBUTES))
            for identifier, span in params.spans.items()
        }
    )


def initialize(settings: Settings) -> tuple[Langfuse, TracerProvider, InstrumentationSettings]:
    """Initialize one owned provider and Langfuse's native exporting pipeline."""
    # pydantic-settings reads .env independently; ensure the native SDK sees the validated capture policy too.
    os.environ["LANGFUSE_OBSERVE_DECORATOR_IO_CAPTURE_ENABLED"] = "false"
    os.environ["LANGFUSE_MEDIA_UPLOAD_ENABLED"] = "false"
    # Native instrumentation suppresses exception content; event capture is unnecessary in this scope.
    provider = TracerProvider(resource=Resource({"service.name": "muchabo"}), span_limits=SpanLimits(max_events=0))
    client = Langfuse(
        public_key=settings.langfuse_public_key.get_secret_value(),
        secret_key=settings.langfuse_secret_key.get_secret_value(),
        base_url=settings.langfuse_base_url.get_secret_value(),
        tracer_provider=provider,
        mask_otel_spans=mask_spans,
        should_export_span=lambda span: (
            span.instrumentation_scope is not None and span.instrumentation_scope.name in {"muchabo.runtime", "pydantic-ai"}
        ),
    )
    instrumentation = InstrumentationSettings(
        tracer_provider=provider,
        include_content=False,
        include_binary_content=False,
        include_model_request_parameters=False,
    )
    logging.getLogger("httpx").setLevel(logging.WARNING)
    logging.getLogger("httpcore").setLevel(logging.WARNING)
    logging.getLogger("openai").setLevel(logging.WARNING)
    if not logger.hasHandlers():
        logger.addHandler(logging.StreamHandler())
    logger.setLevel(settings.log_level)
    return client, provider, instrumentation


async def shutdown(client: Langfuse, provider: TracerProvider) -> None:
    """Flush and shut down workers off the event loop after all streams drain."""
    try:
        await asyncio.to_thread(client.flush)
    finally:
        try:
            await asyncio.to_thread(client.shutdown)
        finally:
            await asyncio.to_thread(provider.shutdown)


def diagnostic(
    code: DiagnosticCode,
    attributes: dict[str, str],
    duration_ms: float = 0,
    *,
    reason: DiagnosticReason | None = None,
    upstream_status: int | None = None,
) -> None:
    """Emit fixed failure categories and server-controlled correlation fields."""
    fields = {key: value for key, value in attributes.items() if key in CORRELATION_FIELDS}
    record: dict[str, object] = {"event_code": code, **fields, "duration_ms": duration_ms}
    if reason is not None:
        record["reason"] = reason
    if upstream_status is not None:
        record["upstream_status"] = upstream_status
    level = logging.WARNING if code in {"RUN_FAILED", "RUN_TIMEOUT", "INVALID_CONFIGURATION", "CONFIGURATION_UNAVAILABLE"} else logging.INFO
    logger.log(level, json.dumps(record, sort_keys=True))
