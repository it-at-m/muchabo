# Langfuse Tracing Contract

This is an operator-facing observability contract for `muchabo-backend/`; it does not change the public AG-UI response. Langfuse receives operational metadata and explicitly approved conversation and execution content. It is not a conversation store for runtime retrieval, but exported content may persist under the configured Langfuse retention policy. Operators must review access and retention before enabling this content-bearing telemetry.

## Activation and configuration

- The runtime always attempts tracing. Configure an explicit approved `LANGFUSE_BASE_URL`, `LANGFUSE_PUBLIC_KEY` and `LANGFUSE_SECRET_KEY` through deployment environment variables or local `.env`; never commit keys. Since Pydantic Settings reads `.env` without necessarily populating process environment, application settings must read these values explicitly and pass them to the SDK. Explicitly enable SDK tracing when configured rather than relying on SDK defaults.
- Missing, invalid or unavailable tracing configuration leaves chat operational and emits a sanitized operator warning; trace delivery is therefore not guaranteed. Operators control Langfuse access and retention; the SDK 5.3.0 requires Langfuse Cloud or a self-hosted instance at least 4.59.0.
- Configure one shared OpenTelemetry tracer provider for the Langfuse SDK and Pydantic AI instrumentation; verify with a controlled exporter that framework spans and the manually created observations actually reach the same trace. Do not rely on an unrelated global provider or assume successful initialization proves export.

## Span and data boundary

For each valid, rate-admitted run, create an internally generated trace ID and a run observation. Add an admin lookup observation and a model observation as children when those operations occur. Close spans for successful, failed and cancelled runs. No model observation is required when generation never starts. Include the approved content listed below in the relevant observations. Group runs sharing the same AG-UI `threadId` in one Langfuse session while the same Langfuse secret is in use; do not export the raw ID. This release rejects tool calls and does not execute tools; if a future feature adds tools, its approved tool-call inputs and results may be traced only after applying this contract's redaction and export checks.

Derive the session ID as the lowercase hexadecimal HMAC-SHA256 of the UTF-8 `threadId`, using the Langfuse secret key and a fixed application-specific domain separator; propagate it as Langfuse `session_id` to the root and child observations. The pseudonym is linkable operational metadata, not an authorization mechanism: callers control their own `threadId`. Use the same secret and derivation across replicas to maintain grouping. Rotating the Langfuse secret intentionally starts new session groups; continuity across rotation is not required. Never store or export the HMAC key or raw identifier. See the [Langfuse sessions documentation](https://langfuse.com/docs/observability/features/sessions).

| Allowed data | Meaning |
| --- | --- |
| Internally generated trace/span IDs; fixed operation names | Correlation within one run only. |
| HMAC-derived session pseudonym | Groups multiple runs sharing the same thread ID; retained according to Langfuse policy. |
| Start/end timing and duration | Performance and latency. |
| Fixed outcome enum: success, error or cancelled | Operational result without exception detail. |
| Fixed configuration-source enum: `admin` or `default` | Identifies whether fallback occurred. |
| Configured model identifier and available input/output token counts | Operational model and usage information; omit unavailable counts rather than fabricate values. |
| User messages, supplied user/assistant history and generated responses | Conversation content needed to understand the run; redact credentials, secrets, raw caller IDs and IP addresses before export. |
| Operational decision summaries and approved agent execution state | Explain choices and execution progress; exclude hidden chain-of-thought, system prompts, credentials and secrets. The current request accepts only empty agent state. |
| Tool-call inputs and results, if a future feature supports tool execution | Not emitted by this model-only release; any future tool content must pass the same redaction and allowlist. |

Do **not** export system/developer prompts; chatbot UUIDs; caller-supplied run, thread or message IDs; IP addresses; headers; credentials or secrets; raw upstream URLs or payloads; exception text or stack traces; hidden chain-of-thought; or arbitrary caller-controlled span attributes. Redact known configured credential/secret values, recognizable credential material, the request's raw caller identifiers, chatbot UUID and source IP from permitted content before export. Apply an explicit allowlist to every outgoing field, including attributes, events, status descriptions and resource metadata. Drop an observation (or the entire affected trace when necessary) if sanitization cannot establish that excluded values are absent. The model identifier is the configured model name, not a caller-provided label. Trace IDs must not be derived from caller identifiers.

Configure Pydantic AI instrumentation to capture only the content needed by this contract, while excluding model-request parameters and binary content. Its content capture can include system instructions, messages, completions, tool data and other content, so an export-time allowlist MUST remove system/developer prompts and unsupported fields, redact credentials and secrets, and retain only the approved conversation content and execution summaries above. This does not sanitize custom spans, metadata, resources or independently instrumented HTTP traffic: do not enable HTTP body/header capture, and apply the sanitizer to the **whole** outgoing payload, including attributes, events, status descriptions and resource metadata. Allow fields necessary for Langfuse/OTel correlation and rendering only if they pass the same checks. If sanitization fails, drop the affected span rather than export it. Transport authentication headers are used only for Langfuse delivery and are never part of trace data or logs.

## Failure and lifecycle

Initialize once per application lifespan and export in the background. Initialization or export failure, missing credentials and collector outages must not block generation, change SSE events or expose secrets. Report tracing problems to operators with a fixed sanitized warning; do not claim a trace was delivered without verifying the collector. Flush/shut down best-effort with a bounded shutdown budget; loss of buffered spans is acceptable. Do not swallow cancellation of the chat request.

## Required verification

- With a controlled exporter, verify one correlated trace per successful, fallback and failed run, correct source/outcome/model/available usage, all approved user/history/response content available up to each outcome, decision/state summaries, and completion of spans. Assert two turns with the same thread ID and secret share a session pseudonym, different IDs do not, rotation starts a new group, and raw IDs never appear. Verify grouping across instances configured with the same secret.
- Seed distinctive user/history/response content, decision and agent-state fields, UUID, caller IDs, IP, credentials/secrets, raw upstream body and exception strings. Assert the approved content is present, secret values are redacted, and forbidden values do not occur anywhere in actual exported payloads for success, failure and cancellation. Exercise future tool-call content at the sanitizer boundary without enabling tool execution in this release. Verify sanitizer failure drops spans.
- Verify missing settings export nothing and produce a sanitized operator warning. Simulate initialization and export failures; assert identical chat results and sanitized operator warnings.
- Use a separately provisioned approved Langfuse instance for an opt-in smoke test; check the trace tree and metadata in its UI. Never use production user data or credentials in fixtures.
