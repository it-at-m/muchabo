---

description: "Tasks for the minimal agent runtime"
---

# Tasks: Minimal Agent Runtime

**Input**: `specs/002-minimal-agent-runtime/plan.md`, `spec.md`, `research.md`, `data-model.md`, `quickstart.md`, and `contracts/`.

**Scope**: Implementation and automated tests are limited to `muchabo-backend/`. The admin active-configuration endpoint and generated Python client are integrated; the endpoint requires a bearer identity. This feature adds no admin-token setting; 401/403 therefore use the specified fallback, with credential injection deferred. The frontend, tools, tracing, conversation persistence and admin endpoint are out of scope. No bot evaluation gate is specified for this model-only feature.

**Test discipline**: Write new behavior/contract tests first and demonstrate that they fail before implementing the covered behavior. Keep reused tests passing. Commands below run from `muchabo-backend/` unless otherwise stated. Do not expose or commit credentials.

## Phase 1: Setup

**Purpose**: Establish the selected dependency and verify the existing integration boundary.

- [X] T001 Inspect `admin-backend/api-spec/admin-backend.yaml`, `muchabo-backend/openapi-generator.json`, and the generated-client output `muchabo-backend/generated/admin-backend/` against `muchabo-backend/README.md`; record whether the proposed lookup exists and whether regeneration is needed, and follow the documented generation workflow if needed without editing generated files manually. **Finding:** the active lookup exists in the spec and controller and returns the required fields plus tools; the generated Python client is absent. Regeneration/adoption is deferred with admin service authentication, per the selected scope.
- [X] T002 Add `pydantic-ai-slim[openai,ag-ui]==2.78.0` to `muchabo-backend/pyproject.toml`, update `muchabo-backend/uv.lock` together, and verify dependency resolution and the pinned adapter against Python 3.14.4; report incompatibilities rather than silently changing the design

## Phase 2: Foundational

**Purpose**: Shared, request-scoped configuration and lifecycle needed by the stories.

- [X] T003 [P] Add failing settings behavior tests in `muchabo-backend/test/test_runtime_settings.py` for `.env` model URL, default model, credentials and admin URL template, including missing settings without exposing secret values
- [X] T004 Add operator-supplied model URL, default model, optional credential and admin URL template to `muchabo-backend/muchabo/settings.py`, preserving existing settings and `.env` behavior; never accept upstream URLs or credentials from a caller
- [X] T005 Add app-lifespan ownership of a reusable async admin HTTP client and explicit anonymous request context in `muchabo-backend/muchabo/app.py`, ensuring cleanup and preserving `/` and `/api/healthz`
- [X] T006 Run `uv run --frozen pytest test/test_app.py test/test_runtime_settings.py` from `muchabo-backend/` to verify existing `muchabo-backend/test/test_app.py` endpoints and shared settings before story work

**Checkpoint**: Shared settings, anonymous context and upstream client lifecycle are available. Public exposure also requires an operator assessment of abuse and model-cost risk because runtime rate limiting is out of scope.

## Phase 3: User Story 1 — Receive a streamed response (P1) 🎯 MVP

**Goal**: Accept a chatbot UUID and request-scoped conversation, apply an available selected configuration, and stream a real model response through AG-UI.

**Independent test**: With a controlled usable configuration and model, send a follow-up containing ordered history; observe the first chunk before releasing the second and then a successful completion. A subsequent request with no history must not reuse earlier messages.

### Tests for User Story 1

- [X] T007 [P] [US1] Add failing public request and AG-UI event contract tests in `muchabo-backend/test/test_chat_contract.py` for malformed UUID, empty/whitespace current message and invalid history rejected without admin/model calls, the valid UUID route, empty default protocol fields, supported `protocolVersion`, text event sequence and matching thread/run metadata, based on `specs/002-minimal-agent-runtime/contracts/chat-runtime.md`
- [X] T008 [P] [US1] Add failing controlled-model behavior tests in `muchabo-backend/test/test_chat_history.py` for ordered user/assistant history, current message last, selected model/prompt/temperature, omitted and empty history, repeated independent runs, ignored admin tool assignments and no tool execution
- [X] T009 [P] [US1] Add failing real-loopback streaming tests in `muchabo-backend/test/test_chat_streaming.py`: gate the second model chunk until the client has received the first, then assert completion; exercise ten successful runs and first text within five seconds for at least nine; disconnect and verify upstream cancellation and no resumable history
- [X] T010 [P] [US1] Add a failing controlled OpenAI-compatible provider integration test in `muchabo-backend/test/test_model_integration.py` proving configured model, system instructions and temperature reach the provider and provider chunks reach AG-UI without a live credential

### Implementation for User Story 1

- [X] T011 [US1] Implement basic raw request parsing and rejection in `muchabo-backend/muchabo/chat_input.py`: `chatbot_id` — "Required UUID supplied by the caller; it identifies the chatbot, not a configuration or version."; `history` — "Ordered user and assistant text messages only; omitted or empty means no history."; `current_message` — "One user text message with at least one non-whitespace character." Preserve order and prevent caller messages from replacing the configured prompt; defer the remaining unsupported AG-UI input checks to T024
- [X] T012 [US1] Implement the request-scoped model/AG-UI streaming adapter in `muchabo-backend/muchabo/chat_runtime.py`, using configured model, per-run instructions and temperature, no tools or checkpointer, and clean upstream cancellation on disconnect
- [X] T013 [US1] Register `POST /public/chatbots/{chatbot_id}/runs` in `muchabo-backend/muchabo/app.py` with explicit anonymous context, selected-configuration injection and SSE lifecycle per `specs/002-minimal-agent-runtime/contracts/chat-runtime.md`; keep conversation and protocol metadata request-scoped
- [X] T014 [US1] Run `uv run --frozen pytest test/test_chat_contract.py test/test_chat_history.py test/test_chat_streaming.py test/test_model_integration.py` from `muchabo-backend/`, including the gated real-socket test in `muchabo-backend/test/test_chat_streaming.py`; fix failures without weakening assertions

**Checkpoint**: A controlled selected configuration produces a truly incremental, stateless response. This MVP is not safe for public deployment until US2 and US3 are complete.

## Phase 4: User Story 2 — Use the chatbot's configuration or a visible fallback (P1)

**Goal**: Perform one admin-selected configuration lookup per valid request and visibly identify every fallback before response text.

**Independent test**: With a controlled admin service, compare a successful lookup with unavailable, 404, 401/403, timeout and malformed responses; inspect selected model settings and notice ordering, including when the default model is unavailable.

### Tests for User Story 2

- [X] T015 [P] [US2] Add failing admin-consumer contract tests in `muchabo-backend/test/test_admin_configuration.py` for one UUID GET, unchanged admin-selected configuration regardless of versions, ignored extra/tool fields, 2-second overall deadline, cancellation, network failure, 404/401/403/other non-2xx, malformed JSON, missing fields, empty model, non-string prompt, boolean/non-finite temperature and empty prompt acceptance, following `specs/002-minimal-agent-runtime/contracts/admin-configuration.md`
- [X] T016 [P] [US2] Add failing end-to-end fallback tests in `muchabo-backend/test/test_configuration_fallback.py` for each failure category, no notice on usable admin configuration, `configuration_fallback` after `RUN_STARTED` and before text, fixed fallback prompt/temperature with deployed default model, and fallback followed by failure when default connection/model is missing

### Implementation for User Story 2

- [X] T017 [US2] Implement effective configuration in `muchabo-backend/muchabo/agent_config.py` with these exact field rules from `specs/002-minimal-agent-runtime/data-model.md`: `model_name` — "Non-empty model identifier from admin or the deployed default model setting."; `prompt` — "String from admin; built-in fallback is `You are a helpful assistant. Answer clearly and concisely. If you do not know, say so.`"; `temperature` — "Finite number from admin; fallback is `0.2`."; `source` — "Request-scoped `admin` or `default`; only `default` is signaled to callers." Reject booleans as temperatures and allow an admin-supplied empty prompt
- [X] T018 [US2] Implement the temporary admin GET adapter in `muchabo-backend/muchabo/admin_config.py` using the lifespan-scoped client, operator-controlled UUID URL template, finite timeouts and a 2-second overall deadline; use returned configuration without version selection, default on all lookup failures, and propagate cancellation without logging raw bodies or secrets
- [X] T019 [US2] Wire one lookup per valid run and emit the exact fallback `CUSTOM` event specified in `specs/002-minimal-agent-runtime/contracts/chat-runtime.md` before any model text in `muchabo-backend/muchabo/app.py` and `muchabo-backend/muchabo/chat_runtime.py`, including when default generation fails
- [X] T020 [US2] Run `uv run --frozen pytest test/test_admin_configuration.py test/test_configuration_fallback.py test/test_chat_history.py` from `muchabo-backend/` and verify `specs/002-minimal-agent-runtime/contracts/admin-configuration.md` describes the implemented endpoint, bearer-auth requirement, and deferred runtime credential integration

**Checkpoint**: The returned admin configuration is used as-is or the shared fallback is announced before text; admin access denial does not disclose protected configuration or establish authorization.

## Phase 5: User Story 3 — Operate the public runtime safely (P2)

**Goal**: Reject invalid requests before upstream calls and return sanitized stream failures. Runtime rate limiting is out of scope for this release.

**Independent test**: Submit invalid requests; simulate generation failures before/after text and incomplete finishes; verify actionable errors without upstream calls on rejection or leaked secrets.

### Tests for User Story 3

- [X] T021 [P] [US3] Add validation contract tests in `muchabo-backend/test/test_chat_validation.py` for missing UUID, missing/invalid messages, non-user final message, unsupported system/developer/tool/unknown roles, tool calls, multimodal content and nonempty state/tools/context/forwardedProps; assert actionable 422 and no admin/model calls, demonstrate failures for behavior not yet implemented, and keep the basic validation and accepted-default regression tests from `muchabo-backend/test/test_chat_contract.py` passing
- [X] T022 [P] [US3] Add failing provider/stream failure tests in `muchabo-backend/test/test_chat_failures.py` for failure before text, failure after partial text, missing terminal finish reason and `length` truncation; assert generic actionable `RUN_ERROR`, no `RUN_FINISHED`, and no credential, upstream body, exception, stack trace or internal detail in response or captured logs
- [X] T023 [P] [US3] Add failing local-settings integration tests in `muchabo-backend/test/test_local_configuration.py` that load a temporary `.env`, use its service URL/default model/credential with a controlled provider, and verify secrets never appear in fallback, error or successful output

### Implementation for User Story 3

- [X] T024 [US3] Add the remaining raw AG-UI subset validation and actionable 422 responses before admin/model calls in `muchabo-backend/muchabo/chat_input.py` and `muchabo-backend/muchabo/app.py`, preserving T011's basic validation and accepting the pinned client's supported `protocolVersion` and empty default fields
- [X] T025 [US3] Sanitize SDK/provider errors and logs in `muchabo-backend/muchabo/chat_runtime.py`: require a terminal finish reason, treat truncation including `length` as failure, emit actionable generic `RUN_ERROR` even after partial text, never emit success for failed runs, and propagate disconnect cancellation
- [X] T026 [US3] Run `uv run --frozen pytest test/test_chat_contract.py test/test_chat_validation.py test/test_chat_failures.py test/test_local_configuration.py test/test_chat_streaming.py` from `muchabo-backend/`; verify rejected requests cause no upstream calls

**Checkpoint**: All specified anonymous input, secret-redaction and incomplete-stream failure behavior is covered before public exposure; abuse and model-cost risk is assessed separately.

## Final Phase: Polish & Cross-Cutting Concerns

- [X] T027 [P] Update `muchabo-backend/README.md` and `specs/002-minimal-agent-runtime/quickstart.md` with local `.env` settings, provider finish-reason requirement, the implemented admin endpoint/auth status and generated-client follow-up, fallback-on-denial tradeoff, no persistence/tools, accessible consumer notice/error obligations, and the absence of runtime rate limiting plus the public-exposure risk assessment
- [X] T028 Add a separately provisioned pinned `@ag-ui/client` `HttpAgent` 1.0.5 interoperability check in `muchabo-backend/test/ag_ui_client_check/` and its execution instructions in `muchabo-backend/README.md`: verify `protocolVersion`, empty defaults, multi-turn history, custom-event subscription before text, completion, `onRunErrorEvent`, 422 and disconnect against a running backend; do not change the frontend
- [X] T029 Run the `muchabo-backend/` checks `uv run --frozen ruff format --check .`, `uv run --frozen ruff check .`, `uv run --frozen ty check`, and `uv run --frozen pytest`, including `muchabo-backend/test/test_app.py`; resolve failures and report any missing lockfile or incompatible environment
- [X] T030 Execute the separately provisioned client check from `muchabo-backend/test/ag_ui_client_check/` and the controlled acceptance matrix in `specs/002-minimal-agent-runtime/quickstart.md`; record results for ten streams, four fallback categories, negative/incomplete-stream cases and timing without secrets. **Verified:** all 74 Python backend tests passed, including the controlled streaming/fallback matrix; `npm run check` passed against the running backend for successful streaming, fallback ordering, HTTP 422 validation and disconnect. No credentials were recorded.
- [X] T031 Perform the opt-in real-provider fallback/streaming smoke test in `specs/002-minimal-agent-runtime/quickstart.md` only with a separately provisioned service and credentials; report it as unverified if unavailable, and never commit `.env` or credentials. **Unverified:** no separately provisioned provider was authorized for this session; no `.env` values were read.
- [X] T032 Have two reviewers independently check fallback identification and actionable invalid-request retry guidance against `specs/002-minimal-agent-runtime/spec.md` SC-005, and record any missing reviewer or failed scenario. **Status (user-reported):** the review passed.
- [X] T033 Review `muchabo-backend/README.md`, `specs/002-minimal-agent-runtime/contracts/` and `specs/002-minimal-agent-runtime/quickstart.md` for consistent field meanings, implemented admin endpoint/auth status, accurate references and formatting; review the implementation diff for constitution compliance and absence of frontend, tools, tracing or persisted conversation changes

## Acceptance and Edge-Case Traceability

| Coverage | New or existing behavior tests and execution |
| --- | --- |
| US1 scenarios 1–4; FR-001/002/004/006/007; SC-001 | `test_chat_contract.py`, `test_chat_history.py`, `test_chat_streaming.py`, `test_model_integration.py`; run T014. T009 gates chunk two until the client observes chunk one on a real socket, checks ten runs and disconnect cleanup. |
| US2 scenarios 1–4; FR-003/004/005; SC-002 | `test_admin_configuration.py`, `test_configuration_fallback.py`, `test_chat_history.py`; run T020. Explicitly cover unavailable, 404, 401/403, timeout, malformed/invalid fields, empty prompt, returned version and ignored tools. |
| US3 scenarios 1–4; FR-008/009/010/011; SC-003 | `test_chat_validation.py`, `test_chat_failures.py`, `test_local_configuration.py`, `test_chat_streaming.py`; run T026. Cover invalid input, `.env`, redaction, missing finish and `length`. |
| Spec edge cases 1–8; FR-012 | T008–T009, T015–T016, T021–T025 cover malformed versus unknown UUID, config constraints, unavailable default, empty history and forbidden roles, disconnect/no recovery, incomplete streams, rejected upstream calls and denial fallback; T027/T033 verify unchanged field meanings and public-exposure guidance. Execute via T014, T020, T026 and T029. |
| SC-004/005 and consumer compatibility | T009/T014 cover controlled first-segment timing; T028/T030 cover the pinned official consumer; T032 records two independent human reviews. T031 is a separate opt-in live-provider smoke test, not a substitute for automated tests. |
| Existing app behavior and module quality | `muchabo-backend/test/test_app.py` remains passing through T006 and T029; T029 runs the complete affected-module test and quality suite. |

## Dependencies & Execution Order

- Phase 1 precedes Phase 2; Phase 2 precedes all stories. T001 may reveal missing generated client or integration coordination; report blockers rather than inventing an existing endpoint.
- US1 establishes the streamed endpoint. US2 depends on US1's endpoint and model adapter. US3 integrates validation and sanitized stream failures into that endpoint; its test design can begin after Phase 2, but implementation must integrate with US1/US2. US2 and US3 are separately verifiable with controlled services, not independent deployment prerequisites.
- `Setup → Foundation → US1 → US2 → US3 → Polish` is the integration order. Before public exposure, complete US3 and module quality checks and assess abuse/cost risk as described in the deployment guidance.
- Within each story, write and observe failing tests first; create models before adapters, adapters before route integration, then run that story's verification task. Do not run tasks marked `[P]` in parallel if they share a modified file or an unmet prerequisite.

## Parallel Examples

- **US1**: After the foundation, T007, T008, T009 and T010 can be authored concurrently in their separate test files; implement T011–T013 in dependency order.
- **US2**: After US1, T015 and T016 can be authored concurrently; T017 precedes T018 and T019.
- **US3**: After US1, T021 can reuse its passing validation tests. T022 and T023 can be authored concurrently after the foundation; implement validation and error handling in order, coordinating changes to `app.py` and `chat_runtime.py` after US2.
- **Polish**: T027 can be drafted alongside story implementation; serialize it with T028, which also edits `muchabo-backend/README.md`.

## Implementation Strategy

1. Complete setup and foundation, then deliver US1 with controlled config/model fixtures as an internal MVP; verify true incremental streaming and stateless history before continuing.
2. Add US2's real lookup adapter and visible shared fallback, test success and each failure mode independently.
3. Add US3's request validation and sanitized incomplete-stream handling. Assess abuse and model-cost risk before public exposure; rate limiting is deferred.
4. Finish full module checks, official-client interoperability, two-reviewer acceptance and the separately provisioned live smoke test; explicitly report unavailable external checks rather than claiming they passed.

## Phase 6: Convergence

Earlier tasks describe the original temporary admin adapter; the generated-client integration now supersedes those implementation details without changing the required runtime behavior.

- [X] T035 CRITICAL Add an actionable response and automated behavior test for a missing chatbot UUID in `muchabo-backend/muchabo/app.py` and `muchabo-backend/test/test_chat_validation.py`, asserting no admin or model call per Constitution II and US3/AC1 (partial). **Verified:** both omitted and empty path segments return actionable 422 without upstream calls.
- [X] T036 CRITICAL Handle malformed admin responses that raise generated-client parsing errors, including non-list `tools`, in `muchabo-backend/muchabo/admin_config.py`; test that fallback is announced before text without exposing details and cancellation still propagates per FR-005 and US2/AC2 (contradicts). **Verified:** generated-client `TypeError` and unknown-charset `LookupError` are treated as lookup failures; end-to-end fallback and cancellation tests pass.
- [X] T037 Exercise each admin failure category end to end in `muchabo-backend/test/test_configuration_fallback.py`, including unavailable service, timeout, 404, 401/403, malformed JSON, unknown response charset and unusable fields, asserting the fixed default and notice before generated text per T016 and SC-002 (partial). **Verified:** the failure matrix, including malformed tool metadata and unknown charset, uses the default and emits the notice before text.
- [X] T038 Verify `specs/002-minimal-agent-runtime/quickstart.md` and related feature documentation accurately describe the generated admin client, local generation, base URL and authentication limits, correcting remaining inconsistencies per T027 and T033 (partial). **Verified:** spec assumptions, plan, research, admin contract, quickstart, task scope and backend README now describe the generated-client integration and authentication boundary consistently.
- [X] T039 Run the separately provisioned pinned AG-UI client success, validation, disconnect and run-error checks against a controlled backend and record the results without credentials; report provisioning blockers if unavailable per T030 (partial). **Verified:** `check.mjs` and `check-run-error.mjs` both passed against an isolated backend using a local OpenAI-compatible mock that returned a deterministic HTTP 500 for the failure request. The normal client check also verified successful streaming, fallback ordering, HTTP 422 validation and disconnect. No credentials were recorded.
- [X] T040 Review and document the intentional generated admin client integration against the admin OpenAPI contract, module boundary, reproducible generation and fallback requirements; retain it unless review identifies a concrete incompatibility per plan: admin adapter (unrequested). **Reviewed:** OpenAPI `getActive` is bearer-protected `GET /chatbots/{chatbotId}/configuration` returning `ChatbotConfigResponseDTO`; the generated method and response model match that contract, the pinned generator is used during image build, tests confirm no caller/admin credential is injected and 401/403 fall back, and runtime code depends only on the generated HTTP client.

## Phase 7: Convergence

- [X] T041 Add a real-socket regression that disconnects mid-stream, sends a subsequent request for the same thread without prior messages, and verifies the partial conversation is not resumed per FR-007 and T009 (partial). **Verified:** the follow-up uses the same thread ID and only its newly supplied message reaches the model; neither partial text nor the disconnected prompt is resumed.
- [X] T042 Reconcile the README and quickstart public-exposure guidance with the anonymous runtime and operator-selected external controls; keep authentication implementation in its separately scoped future feature per FR-010 and plan: public exposure (unrequested). **Verified:** both documents now call for an operator risk assessment and external controls as appropriate without making authentication an implementation requirement of this feature.
