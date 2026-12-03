# Langfuse Tracing Contract

This is an operator-facing observability contract for `muchabo-backend/`; it does not change the public AG-UI response. Langfuse is an external destination for operational metadata, not a conversation store.

## Activation and configuration

- The runtime always attempts tracing. Configure an explicit approved `LANGFUSE_BASE_URL`, `LANGFUSE_PUBLIC_KEY` and `LANGFUSE_SECRET_KEY` through deployment environment variables or local `.env`; never commit keys. Since Pydantic Settings reads `.env` without necessarily populating process environment, application settings must read these values explicitly and pass them to the SDK. Explicitly enable SDK tracing when configured rather than relying on SDK defaults.
- Missing, invalid or unavailable tracing configuration leaves chat operational and emits a sanitized operator warning; trace delivery is therefore not guaranteed. Operators control Langfuse access and retention; the SDK 5.3.0 requires Langfuse Cloud or a self-hosted instance at least 4.59.0.
- Configure one shared OpenTelemetry tracer provider for the Langfuse SDK and Pydantic AI instrumentation; verify with a controlled exporter that framework spans and the manually created observations actually reach the same trace. Do not rely on an unrelated global provider or assume successful initialization proves export.

## Span and data boundary

For each valid, rate-admitted run, create an internally generated trace ID and a run observation. Add an admin lookup observation and a model observation as children when those operations occur. Close spans for successful, failed and cancelled runs. No model observation is required when generation never starts. Group all runs sharing the same AG-UI `threadId` in one Langfuse session without exporting that raw ID.

Derive the session ID as the lowercase hexadecimal HMAC-SHA256 of the UTF-8 `threadId`, using the Langfuse secret key and a fixed application-specific domain separator; propagate it as Langfuse `session_id` to the root and child observations. The pseudonym is linkable operational metadata, not an authorization mechanism: callers control their own `threadId`. Use the same secret and derivation across replicas to maintain grouping; rotating the secret starts new session groups. Never store or export the HMAC key or raw identifier. See the [Langfuse sessions documentation](https://langfuse.com/docs/observability/features/sessions).

| Allowed data | Meaning |
| --- | --- |
| Internally generated trace/span IDs; fixed operation names | Correlation within one run only. |
| HMAC-derived session pseudonym | Groups multiple runs sharing the same thread ID; retained according to Langfuse policy. |
| Start/end timing and duration | Performance and latency. |
| Fixed outcome enum: success, error or cancelled | Operational result without exception detail. |
| Fixed configuration-source enum: `admin` or `default` | Identifies whether fallback occurred. |
| Configured model identifier and available input/output token counts | Operational model and usage information; omit unavailable counts rather than fabricate values. |

Do **not** export prompts, user/assistant messages or generated text; chatbot UUIDs; caller-supplied run, thread or message IDs; IP addresses; headers; credentials; raw upstream URLs or payloads; exception text, stack traces; or arbitrary caller-controlled span attributes. The model identifier is the configured model name, not a caller-provided label. Trace IDs must not be derived from caller identifiers.

Set Pydantic AI instrumentation to exclude content and model-request parameters. This does not sanitize custom spans, metadata, resources or independently instrumented HTTP traffic: do not enable HTTP body/header capture, and apply an export-time allowlist to the **whole** outgoing payload, including attributes, events, status descriptions and resource metadata. Allow fields necessary for Langfuse/OTel correlation and rendering only if they cannot contain the excluded values. If sanitization fails, drop the affected span rather than export it. Transport authentication headers are used only for Langfuse delivery and are never part of trace data or logs.

## Failure and lifecycle

Initialize once per application lifespan and export in the background. Initialization or export failure, missing credentials and collector outages must not block generation, change SSE events or expose secrets. Report tracing problems to operators with a fixed sanitized warning; do not claim a trace was delivered without verifying the collector. Flush/shut down best-effort with a bounded shutdown budget; loss of buffered spans is acceptable. Do not swallow cancellation of the chat request.

## Required verification

- With a controlled exporter, verify one correlated trace per successful, fallback and failed run, correct source/outcome/model/available usage, and completion of spans. Assert two turns with the same thread ID share a session pseudonym, different IDs do not, and raw IDs never appear. Verify grouping across instances configured with the same secret.
- Seed distinctive prompt, history, response, UUID, caller IDs, IP, keys, raw upstream body and exception strings; assert none occurs anywhere in actual exported payloads for success, failure and cancellation. Verify failure in the sanitizer drops spans.
- Verify missing settings export nothing and produce a sanitized operator warning. Simulate initialization and export failures; assert identical chat results and sanitized operator warnings.
- Use a separately provisioned approved Langfuse instance for an opt-in smoke test; check the trace tree and metadata in its UI. Never use production user data or credentials in fixtures.
