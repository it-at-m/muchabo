# Feature Specification: Minimal Agent Runtime

**Feature Branch**: `45-backend-core-runtime`

**Created**: 2026-12-03

**Status**: Draft

**Input**: User description: "minimal agent runtime quiz me for details", supplemented by the user's answers about configuration lookup, streaming, model access and fallback, and the request to integrate Langfuse tracing.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Receive a streamed response (Priority: P1)

As an anonymous caller, I want to send a message and optional conversation history for a chatbot and receive its answer as it is generated, so that I can have a multi-turn conversation without waiting for the entire response.

**Why this priority**: Producing a useful response is the core value of the runtime.

**Independent Test**: Send a valid request with a chatbot identifier and history using an available configuration and model service; observe the streamed response and the effect of the supplied history.

**Acceptance Scenarios**:

1. **Given** an available configuration and model service, **When** a caller submits a valid chatbot identifier and user message, **Then** the caller receives response text incrementally and a completion indication (FR-001, FR-002, FR-003, FR-004, FR-006).
2. **Given** a previous user message and assistant reply supplied in order, **When** a caller submits a follow-up, **Then** the runtime passes that conversation context and the new message to the model in order (FR-002).
3. **Given** a selected configuration, **When** a response is generated, **Then** the configured model, prompt and temperature are applied (FR-004).
4. **Given** a valid conversation, **When** a later request omits its prior messages, **Then** the runtime does not retrieve or silently reuse earlier conversation history (FR-007).

---

### User Story 2 - Use the chatbot's configuration or a visible fallback (Priority: P1)

As a caller, I want the runtime to use the configuration chosen for my chatbot, or tell me when it uses the default instead, so that I know which kind of response I am receiving.

**Why this priority**: Configuration determines the agent's behavior, and fallback must not be mistaken for the requested configuration.

**Independent Test**: Exercise one successful lookup and separately failed lookups, including a missing chatbot, access denial and malformed configuration; inspect the configuration used and caller-visible fallback notice.

**Acceptance Scenarios**:

1. **Given** the administration service returns a usable configuration for a chatbot UUID, **When** a caller starts a conversation, **Then** the returned configuration is used without a fallback notice (FR-003, FR-004).
2. **Given** a lookup fails because the service is unavailable, returns an error including not found or access denial, or returns an unusable configuration, **When** a valid request is processed, **Then** the runtime uses the built-in default and informs the caller before presenting generated response text (FR-005).
3. **Given** the admin-selected configuration is unavailable, **When** the default is used, **Then** its prompt is "You are a helpful assistant. Answer clearly and concisely. If you do not know, say so." and its temperature is 0.2; the deployed default model is used (FR-005, FR-008).
4. **Given** a chatbot with multiple configurations, **When** the administration service returns one for its UUID, **Then** the runtime uses that returned configuration without independently selecting a version (FR-003).

---

### User Story 3 - Operate the public runtime safely (Priority: P2)

As an operator, I want invalid requests, excessive traffic and service failures to be handled predictably, so that anonymous callers receive useful feedback and secrets are not disclosed.

**Why this priority**: Anonymous access needs clear limits and safe failure behavior.

**Independent Test**: Send invalid and excessive requests and simulate model failures before and during a response; verify visible outcomes and absence of credentials in responses.

**Acceptance Scenarios**:

1. **Given** a missing or malformed chatbot UUID, an empty message, or an invalid history, **When** a caller submits a request, **Then** it is rejected with an actionable error and no model request is made (FR-001, FR-009).
2. **Given** a caller has submitted 20 accepted requests in one minute, **When** that caller submits another within the same minute, **Then** the request is rejected with a rate-limit indication and no model request is made (FR-010).
3. **Given** the model service cannot produce a complete answer, including a stream ending without a finish reason or with a truncation reason such as `length`, **When** generation fails before or after response text starts, **Then** the caller receives a failure indication rather than a successful completion; any already delivered text is not represented as a complete answer (FR-011).
4. **Given** local service settings and credentials, **When** a caller receives a response, fallback notice or error, **Then** those credentials and internal service error details are not exposed (FR-008, FR-011).
5. **Given** a local `.env` with a service address, default model name and required credentials, **When** the default configuration is used, **Then** the runtime connects using those settings (FR-008).

---

### User Story 4 - Observe agent runs (Priority: P2)

As an operator, I want to inspect agent run timings, outcomes and relevant conversation and execution content in Langfuse, so that I can diagnose failures and configuration fallbacks while excluding credentials and secrets.

**Why this priority**: Operators need visibility into the new runtime while protecting anonymous callers' data.

**Independent Test**: Configure a controlled collector, run successful, fallback and failed requests including multiple turns in one session, and inspect exported records. Repeat with missing credentials or the collector unavailable.

**Acceptance Scenarios**:

1. **Given** Langfuse is configured and available, **When** an admitted request completes, **Then** its trace records the run and model operation, their durations, outcome, model identifier, configuration source and available token usage (FR-013).
2. **Given** Langfuse is configured and available, **When** a request uses the default configuration or the model fails, **Then** its trace records the fallback or failure outcome without capturing exception messages (FR-013, FR-014).
3. **Given** credentials are absent or Langfuse is unavailable, **When** a valid request is processed, **Then** the chat result and streaming behavior remain independent of tracing and the operator is warned (FR-013, FR-015).
4. **Given** available messages, generated response content, operational decisions and agent state contain distinctive values alongside seeded credentials and secrets, **When** success and error traces are exported, **Then** the approved content available for each run is present, credentials and secrets are redacted, and raw caller identifiers are absent (FR-014).
5. **Given** two requests with the same conversation thread identifier and the same Langfuse secret, **When** both traces are exported, **Then** Langfuse groups them in one session without receiving the raw thread identifier; different thread identifiers and runs after secret rotation produce different session groups (FR-013, FR-014).

### Edge Cases

- A valid but unknown chatbot UUID triggers the visible default, as do admin authorization failures, timeouts and malformed responses; malformed UUID input itself is rejected before lookup.
- A usable admin configuration must provide a non-empty model name, a prompt and a finite numeric temperature; missing or unusable values cause fallback. Version labels do not determine selection in this runtime.
- If lookup fails and the default model or its connection settings are unavailable, the caller sees both the fallback indication and a generation failure, not a fabricated answer.
- An empty history is valid; omitted history is treated as empty. Caller-supplied history contains user and assistant messages only and cannot replace the configured prompt.
- A disconnect ends delivery to that caller; the runtime does not persist the partial conversation for later resumption.
- A model stream ending without a finish reason or with a truncation reason such as `length` is incomplete and MUST produce a failure indication, never successful completion.
- Limits apply to anonymous callers and must not turn a rejected request into a model invocation.
- The default on admin access denial is intentional for this first version: it provides only the shared default, never a protected configuration. Deployments must account for this behavior.
- Tracing initialization, export and shutdown failures must not cause a response failure or expose credentials or secrets; unsent traces may be lost. Traces include conversation and execution content and may persist under Langfuse retention, but are not retrieved as conversation history. Operators must review access and retention before enabling this content-bearing telemetry.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The runtime MUST accept anonymous conversation requests containing a chatbot UUID, a current user message containing at least one non-whitespace character and optional conversation history. It MUST reject missing or malformed identifiers, empty or whitespace-only messages and invalid history before model execution.
- **FR-002**: The runtime MUST preserve the supplied history order, distinguish user and assistant messages, and include the current message after that history. Caller-supplied messages MUST NOT replace the selected configuration's prompt.
- **FR-003**: For each valid, rate-admitted request, the runtime MUST request the configuration associated with the supplied chatbot UUID from the administration service using a REST GET lookup. The administration service decides which single configuration is returned; the runtime MUST NOT choose among versions. The new administration endpoint itself is outside this feature.
- **FR-004**: When lookup returns a usable configuration, the runtime MUST use its model name, prompt and temperature for that request. Tool assignments, if returned, MUST NOT be executed in this feature.
- **FR-005**: On any configuration lookup failure, including a timeout, unavailable service, not found, authorization failure, or malformed or unusable response, the runtime MUST use the built-in default and identify the fallback to the caller before generated text. The default prompt MUST be "You are a helpful assistant. Answer clearly and concisely. If you do not know, say so." and its temperature MUST be 0.2.
- **FR-006**: The runtime MUST generate real model responses through an OpenAI-compatible model service and deliver response text incrementally with a completion indication through the project's AG-UI conversation interface.
- **FR-007**: In this release, the runtime MUST use only the history supplied with the current request and MUST NOT persist or recover conversation history for later chat requests. Langfuse may retain redacted conversation content as traces under the operator's retention policy; the runtime MUST NOT retrieve those traces as chat history. A future feature may introduce a conversation checkpointer under a separately specified contract.
- **FR-008**: Operators MUST be able to supply the model service address, default model name and any required credentials for local operation through `.env`; model service and model values remain deployment decisions. Credentials MUST NOT be included in caller-visible output.
- **FR-009**: Invalid input MUST be rejected with an actionable error; the runtime MUST accept only user and assistant history messages and MUST NOT invoke the model for a rejected request.
- **FR-010**: The anonymous conversation interface MUST be under `/public/**`, retain an explicit anonymous context, and enforce a limit of 20 admitted conversation requests per caller per rolling minute, identifying a caller by its source address. Requests exceeding the limit MUST be rejected with a rate-limit indication without invoking the model; trusted proxy handling must be documented for deployments that use a proxy.
- **FR-011**: When generation fails, including after streaming starts, when the stream ends without a terminal finish reason, or when its terminal reason indicates truncation (such as `length`), the runtime MUST convey failure to the caller without claiming successful completion or exposing credentials or internal service error details.
- **FR-012**: The first release MUST provide model-only conversation behavior: tool execution, persistent conversations and frontend changes are out of scope. A future conversation checkpointer may be introduced separately; this release MUST NOT implement or rely on one. Future capabilities must not require changing the meaning of the chatbot UUID, current message or supplied history. Acceptance: the documented conversation contract assigns those fields only their present meanings and does not reserve them for tools or persistence.
- **FR-013**: The runtime MUST always attempt Langfuse tracing for admitted runs, including run and model-operation duration, success/failure, model identifier, admin/default configuration source and token usage when provided. Traces of requests with the same conversation thread identifier MUST be grouped into one Langfuse session while the same Langfuse secret is in use; rotating that secret starts a new session group. Operators MUST be able to configure the tracing destination and credentials locally through `.env`.
- **FR-014**: Exported traces MUST include user messages, supplied conversation history, generated responses, operational decision summaries and agent execution state needed to explain a run. Tool calls and results MUST be included if tool execution is added in a future feature; this release rejects tool calls and does not execute tools. Traces MUST NOT intentionally include system prompts, chatbot UUIDs, raw caller-supplied identifiers, IP addresses, credentials, raw upstream payloads, exception messages or stack traces. Before export, the runtime MUST redact configured credentials and secrets, recognizable credential patterns and known request identifiers from permitted content; it MUST drop affected observations if sanitization fails. Redaction of unknown secrets in free text is best-effort and cannot guarantee detection. Run trace IDs MUST be internally generated; session grouping MUST use a privacy-preserving pseudonym of the thread identifier.
- **FR-015**: Tracing initialization or export failure, missing credentials or an unavailable tracing service MUST NOT change the chat response or prevent generation. Tracing failures MUST be reported to operators without exposing sensitive values; tracing is best-effort and no delivery guarantee is implied.

### Key Entities *(include if feature involves data)*

- **Chatbot**: Identified by a caller-supplied UUID, used to request one admin-selected configuration.
- **Agent configuration**: A chatbot's model name, prompt and temperature, selected by the administration service; a shared built-in default is used on lookup failure.
- **Conversation request**: Current user message and optional ordered user/assistant history, scoped to one request.
- **Response stream**: Incremental response text, completion or failure indication, and, when applicable, a fallback notice.
- **Operational trace**: A separately retained record of operational metadata plus approved conversation and execution content, with credentials and secrets redacted and caller identifiers pseudonymized or excluded.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In a controlled acceptance run of 10 valid requests with an available configuration and model service, all 10 produce incremental text followed by a completion indication. In the behavior test, pause the controlled model between two chunks and require the client to observe the first chunk before the test releases the second; then verify completion.
- **SC-002**: In acceptance checks for unavailable service, not found, access denial and malformed configuration, 100% use the default and show the fallback notice before any generated text.
- **SC-003**: In acceptance checks for invalid input, rate limiting and generation failures both before and during streaming—including a missing finish reason and a terminal truncation reason such as `length`—100% produce the specified rejection or failure indication, without a false success or exposed credentials.
- **SC-004**: In a controlled model-service fixture, the first response segment is visible within 5 seconds for at least 9 of 10 valid requests. This is an acceptance target, not a guarantee for external service latency.
- **SC-005**: In an acceptance review, two reviewers can independently identify whether a response used the default in all tested fallback cases and explain how to retry an invalid request using the reported error.
- **SC-006**: In controlled checks of successful, fallback and failed runs, 100% of exported traces contain the expected outcome and all approved conversation/execution content available for that run; seeded credentials and secrets are redacted, and raw caller identifiers are absent. Chat behavior remains unchanged in 100% of missing-configuration and unavailable-tracing checks. Two runs with the same thread identifier and Langfuse secret are grouped into one session; different thread identifiers and runs after secret rotation are not.

## Assumptions

- **Affected modules and boundaries**: Implementation is limited to `muchabo-backend/`. The existing frontend is not changed. The administration backend must eventually provide a documented REST GET lookup by chatbot UUID returning one usable configuration; it does not currently expose this core configuration endpoint. Its implementation and selection policy are separate work.
- **Integration contract**: A successful lookup supplies at least model name, prompt and temperature. The precise endpoint path, response representation and administrative access details are to be coordinated with the administration service; until that service exists, unsuccessful lookup invokes the agreed default.
- **Service setup**: The OpenAI-compatible service address and model name are not yet selected. A real response requires an available service, a configured model and any necessary credentials; local `.env` settings supply these deployment-specific values. Secrets are not built in.
- **Behavior and scope**: History is supplied by the caller, not retained or retrieved by the runtime for later chat requests. Redacted conversation content may be retained in Langfuse traces. Tool use, a potential conversation checkpointer, frontend implementation, administration endpoint implementation and configuration management are deferred. Extensibility does not require speculative capabilities in this release.
- **Operational defaults**: The 20-request rolling-minute limit and controlled first-segment target are initial specification defaults, not measured production capacity. Operators must account for shared addresses and trusted proxies when deploying the public interface.
- **Tracing**: Langfuse tracing is always attempted and includes approved conversation and execution content. The operator supplies an approved destination and credentials, reviews access and retention, and controls retention in Langfuse; trace content and pseudonymous session associations may persist there even though conversation history is not stored or retrieved by the runtime. System prompts and configured or recognizable credentials/secrets are excluded or redacted, but unknown secrets in free text may escape detection; chat continues if tracing cannot be delivered.
- **Default and protection**: The built-in prompt and temperature were proposed and accepted for this draft. Fallback on every lookup error, including authorization errors, is an explicit first-version decision, not proof that the requested chatbot exists or that access to its configuration is authorized.
- **Verification**: Automated behavior tests in `muchabo-backend/` must cover every acceptance scenario and important edge case, including controlled administration and model failures; applicable module tests and quality checks remain required. A live model service is needed to demonstrate real operation, while controlled services can make automated tests repeatable.
