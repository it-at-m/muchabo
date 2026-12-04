# Phase 0 Research: Minimal Agent Runtime

## Agent and compatible model

- **Decision**: Use the project-selected Pydantic AI, initially pinning `pydantic-ai-slim[openai,ag-ui]==2.78.0` and locking its compatible dependency graph with `uv`. Use its OpenAI-compatible provider with operator-supplied base URL, model name and credential. Select the model and temperature per request.
- **Rationale**: This directly supports the chosen agent framework, model provider and streamed AG-UI interface without the full bundle of unrelated providers. The release declares compatibility with Python 3.14; dependency resolution and the pinned API must still be verified in implementation.
- **Alternatives considered**: Hand-written model calls would bypass the selected agent framework; the full provider bundle adds unnecessary dependencies. Hardcoding a model or endpoint is impossible because the operator has not chosen them.
- **Sources**: [pydantic-ai-slim 2.78.0](https://pypi.org/project/pydantic-ai-slim/2.78.0/), [compatible providers, v2.78.0](https://github.com/pydantic/pydantic-ai/blob/v2.78.0/docs/models/compatible-apis.md).

## Detecting incomplete model streams

- **Decision**: Require the configured Chat Completions-compatible provider to send a terminal finish reason, and enable the Pydantic AI model profile's `openai_chat_streaming_requires_finish_reason` setting. A stream ending without it must yield sanitized `RUN_ERROR`, not `RUN_FINISHED`.
- **Rationale**: Pydantic AI otherwise treats a clean EOF without a finish reason as successful, which can make a truncated answer look complete. The selected service is still a deployment choice, so operators must verify this compatibility before use.
- **Alternatives considered**: Accepting EOF as success is simpler but violates the feature's requirement not to report a failed partial response as complete.
- **Source**: [Detect incomplete streamed responses, v2.78.0](https://github.com/pydantic/pydantic-ai/blob/v2.78.0/docs/models/compatible-apis.md#detect-incomplete-streamed-responses).

## History and the agent prompt

- **Decision**: Validate the raw AG-UI input first, then construct user/assistant text history in its original order and pass the current user message separately. Apply the selected configuration prompt as Pydantic AI agent instructions for every run, including runs with history. Pass the temperature through model settings.
- **Rationale**: Caller history must not introduce system or tool instructions. In Pydantic AI, prior history affects system-prompt generation; instructions are the documented way to apply per-run agent instructions with history. Verify this property against the pinned release in behavior tests.
- **Alternatives considered**: Trusting client-provided system messages risks replacing the configured prompt; storing history violates the scope; concatenating messages loses structured roles.
- **Sources**: [Pydantic AI message history](https://pydantic.dev/docs/ai/core-concepts/message-history/), [Pydantic AI streaming, v2.78.0](https://github.com/pydantic/pydantic-ai/blob/v2.78.0/docs/output.md).

## Langfuse tracing and privacy

- **Decision**: Add `langfuse==5.3.0` and always attempt tracing using an operator-approved destination and project credentials. Connect the Langfuse SDK and Pydantic AI to the same OpenTelemetry tracer provider. Emit a run observation, an admin-lookup observation and the agent/model observations, and group runs by a keyed pseudonym of the AG-UI thread ID. Use `InstrumentationSettings(include_content=False, include_model_request_parameters=False)` and a separate export-time allowlist across all spans, events and resources; never add HTTP body/header instrumentation or raw user-controlled trace metadata. See [tracing.md](contracts/tracing.md).
- **Rationale**: Langfuse is the project-selected observability platform and the user requested integration. Its SDK and Pydantic AI support OpenTelemetry; a shared provider is required so framework-generated spans reach the configured Langfuse exporter and remain children of the run. Pydantic AI's content exclusion does not cover custom spans, run metadata or separately instrumented HTTP traffic, so it is not sufficient by itself. Export is asynchronous and best-effort; chat must not wait for it.
- **Alternatives considered**: Sending prompts and responses offers richer debugging but would collect potentially sensitive anonymous conversations; not enabled in this feature. Global automatic HTTP instrumentation and raw exceptions are rejected because they may capture headers, request bodies or content. Synchronous export or making Langfuse availability a startup prerequisite would put chat availability at risk.
- **Version and deployment**: Langfuse Python SDK 5.3.0 requires Python >=3.11 and Langfuse Cloud or self-hosted Langfuse >=4.59.0. It must be resolved with the existing dependency graph, and its actual exported payload and compatible self-hosted deployment must be verified during implementation.
- **Sources**: [Langfuse Pydantic AI integration](https://github.com/langfuse/langfuse-docs/blob/main/content/integrations/frameworks/pydantic-ai.mdx), [Langfuse session grouping](https://langfuse.com/docs/observability/features/sessions), [Langfuse Python SDK 5.3.0](https://pypi.org/project/langfuse/5.3.0/), [Pydantic AI instrumentation and privacy, v2.78.0](https://github.com/pydantic/pydantic-ai/blob/v2.78.0/docs/logfire.md#excluding-prompts-and-completions), [Langfuse SDK span filtering](https://github.com/langfuse/langfuse-python/blob/main/langfuse/_client/span_filter.py).

## AG-UI input, events and failure handling

- **Decision**: Use the Pydantic AI AG-UI adapter from a manually controlled FastAPI route. Validate original input and reject unsupported roles, tools and other unsupported features before adapter conversion; a convenience adapter may otherwise skip unsupported input or accept client-side tools. Identify the chatbot in the route. Stream standard AG-UI events and a named `CUSTOM` fallback event after `RUN_STARTED` and before text. Wrap/override SDK error handling to emit a generic `RUN_ERROR` instead of raw exceptions, and release/cancel the stream on disconnect.
- **Rationale**: The selected protocol interoperates with its official client, while a controlled route allows validation, anonymous limiting, lookup, visible fallback and sanitization. A custom event requires clients to subscribe and display it: delivery alone does not make a notice visible in an existing UI. This backend feature documents that consumer obligation; frontend implementation is separate.
- **Alternatives considered**: A custom non-AG-UI stream breaks the project boundary. Emitting fallback as an assistant message can contaminate future history. The unmodified convenience endpoint may expose raw model errors or enable tools and cannot be assumed to insert the notice in the right place.
- **Sources**: [AG-UI schema](https://github.com/ag-ui-protocol/ag-ui/blob/main/docs/spec/1.0/schema.mdx), [HTTP/SSE transport](https://github.com/ag-ui-protocol/ag-ui/blob/main/docs/spec/1.0/basic/transports/http-sse.mdx), [Pydantic AI AG-UI documentation](https://pydantic.dev/docs/ai/integrations/ui/ag-ui/), [SDK error behavior, v2.78.0](https://github.com/pydantic/pydantic-ai/blob/v2.78.0/pydantic_ai_slim/pydantic_ai/ui/ag_ui/_event_stream.py). Main-branch AG-UI documentation is indicative; validate the chosen package versions and official client against actual artifacts.

## Admin lookup and default

- **Decision**: Define a proposed REST GET contract by chatbot UUID with an operator-controlled endpoint template and a 2-second overall deadline. Reuse a lifespan-scoped HTTPX async client. Validate the returned model name, prompt and finite temperature. Any failure, including authorization denial, selects the documented shared default and sends the fallback event. Never reinterpret an admin denial as authorization to the requested configuration.
- **Rationale**: This fulfills the explicitly requested lookup and all-error fallback while preventing indefinite delay and avoiding coupling to admin backend's private Java entities. The endpoint and schema are a consumer proposal, **not** an existing admin service contract; coordinate them before claiming live admin integration.
- **Alternatives considered**: Always using a hardcoded default skips required lookup. Choosing a configuration version locally contradicts the admin ownership decision. Failing closed on admin 401/403 would contradict the user's explicit fallback choice; its security consequences require deployment review.
- **Sources**: [HTTPX 0.28.1 timeout documentation](https://github.com/encode/httpx/blob/0.28.1/docs/advanced/timeouts.md), [HTTPX async client lifecycle](https://github.com/encode/httpx/blob/0.28.1/docs/async.md), [specification](spec.md).

## Anonymous rate limit and proxy boundary

- **Decision**: In a single worker, maintain atomic per-source rolling windows using monotonic timestamps, admitting 20 requests in 60 seconds. Reject the next request with HTTP 429 and `Retry-After`; admission counts even if an upstream subsequently fails. Use the ASGI server's trusted client address; ignore arbitrary forwarding headers, configure trusted proxy addresses and prevent bypass. Clean expired state without evicting active quotas.
- **Rationale**: Meets the specified rate and makes spoofing of client addresses harder without adding a distributed store. Multiple workers or replicas cannot share this in-memory limiter, and restart resets it; require one enforcement process or an appropriately configured shared gateway for those deployments.
- **Alternatives considered**: A fixed window admits bursts across boundaries; trusting all forwarded headers enables bypass; a new distributed store is speculative for the single-process first release.
- **Sources**: [FastAPI behind a proxy](https://fastapi.tiangolo.com/advanced/behind-a-proxy/), [specification](spec.md).

## Verification strategy

- **Decision**: Use Pydantic AI's controlled test model and HTTPX mocks/fixtures for deterministic content, histories, error paths and configuration. Test actual incremental delivery and disconnect on a loopback ASGI server, and run an opt-in live provider smoke test. Add an official pinned AG-UI client compatibility check, including the fallback subscriber and `protocolVersion`, as a separately provisioned consumer check.
- **Rationale**: Controlled fixtures prove failure handling without secrets or external availability; network streaming cannot be established by a potentially buffering in-process ASGI transport alone. FastAPI's async client does not itself trigger application lifespan, so tests must explicitly manage it when needed.
- **Alternatives considered**: Live-service-only tests are nondeterministic and insufficient for failure cases; ordinary in-process responses do not prove real streaming or cleanup.
- **Sources**: [Pydantic AI testing, v2.78.0](https://github.com/pydantic/pydantic-ai/blob/v2.78.0/docs/testing.md), [FastAPI async tests](https://fastapi.tiangolo.com/advanced/async-tests/), [FastAPI streaming responses](https://fastapi.tiangolo.com/advanced/custom-response/), [AG-UI client behavior](https://github.com/ag-ui-protocol/ag-ui/blob/main/sdks/typescript/packages/client/src/apply/default.ts).
