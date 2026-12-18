---

description: "Tasks for the minimal agent runtime"
---

# Tasks: Minimal Agent Runtime

**Input**: `specs/002-minimal-agent-runtime/plan.md`, `spec.md`, `research.md`, `data-model.md`, `quickstart.md`, and `contracts/`.

**Scope**: Implementation and automated tests are limited to `muchabo-backend/`. The admin lookup is a proposed, not yet agreed, interface; the frontend, tools, tracing, conversation persistence and admin endpoint are out of scope. No bot evaluation gate is specified for this model-only feature.

**Test discipline**: Write new behavior/contract tests first and demonstrate that they fail before implementing the covered behavior. Keep reused tests passing. Commands below run from `muchabo-backend/` unless otherwise stated. Do not expose or commit credentials.

## Phase 1: Setup

**Purpose**: Establish the selected dependency and verify the existing integration boundary.

- [ ] T001 Inspect `admin-backend/api-spec/admin-backend.yaml`, `muchabo-backend/openapi-generator.json`, and the generated-client output `muchabo-backend/generated/admin-backend/` against `muchabo-backend/README.md`; record whether the proposed lookup exists and whether regeneration is needed, and follow the documented generation workflow if needed without editing generated files manually
- [ ] T002 Add `pydantic-ai-slim[openai,ag-ui]==2.78.0` to `muchabo-backend/pyproject.toml`, update `muchabo-backend/uv.lock` together, and verify dependency resolution and the pinned adapter against Python 3.14.4; report incompatibilities rather than silently changing the design

## Phase 2: Foundational

**Purpose**: Shared, request-scoped configuration and lifecycle needed by the stories.

- [ ] T003 [P] Add failing settings behavior tests in `muchabo-backend/test/test_runtime_settings.py` for `.env` model URL, default model, credentials and admin URL template, including missing settings without exposing secret values
- [ ] T004 Add operator-supplied model URL, default model, optional credential and admin URL template to `muchabo-backend/muchabo/settings.py`, preserving existing settings and `.env` behavior; never accept upstream URLs or credentials from a caller
- [ ] T005 Add app-lifespan ownership of a reusable async admin HTTP client and explicit anonymous request context in `muchabo-backend/muchabo/app.py`, ensuring cleanup and preserving `/` and `/api/healthz`
- [ ] T006 Run `uv run --frozen pytest test/test_app.py test/test_runtime_settings.py` from `muchabo-backend/` to verify existing `muchabo-backend/test/test_app.py` endpoints and shared settings before story work

**Checkpoint**: Shared settings, anonymous context and upstream client lifecycle are available. The secure public release additionally requires all three stories.

## Phase 3: User Story 1 — Receive a streamed response (P1) 🎯 MVP

**Goal**: Accept a chatbot UUID and request-scoped conversation, apply an available selected configuration, and stream a real model response through AG-UI.

**Independent test**: With a controlled usable configuration and model, send a follow-up containing ordered history; observe the first chunk before releasing the second and then a successful completion. A subsequent request with no history must not reuse earlier messages.

### Tests for User Story 1

- [ ] T007 [P] [US1] Add failing public request and AG-UI event contract tests in `muchabo-backend/test/test_chat_contract.py` for malformed UUID, empty/whitespace current message and invalid history rejected without admin/model calls, the valid UUID route, empty default protocol fields, supported `protocolVersion`, text event sequence and matching thread/run metadata, based on `specs/002-minimal-agent-runtime/contracts/chat-runtime.md`
- [ ] T008 [P] [US1] Add failing controlled-model behavior tests in `muchabo-backend/test/test_chat_history.py` for ordered user/assistant history, current message last, selected model/prompt/temperature, omitted and empty history, repeated independent runs, ignored admin tool assignments and no tool execution
- [ ] T009 [P] [US1] Add failing real-loopback streaming tests in `muchabo-backend/test/test_chat_streaming.py`: gate the second model chunk until the client has received the first, then assert completion; exercise ten successful runs and first text within five seconds for at least nine; disconnect and verify upstream cancellation and no resumable history
- [ ] T010 [P] [US1] Add a failing controlled OpenAI-compatible provider integration test in `muchabo-backend/test/test_model_integration.py` proving configured model, system instructions and temperature reach the provider and provider chunks reach AG-UI without a live credential

### Implementation for User Story 1

- [ ] T011 [US1] Implement basic raw request parsing and rejection in `muchabo-backend/muchabo/chat_input.py`: `chatbot_id` — "Required UUID supplied by the caller; it identifies the chatbot, not a configuration or version."; `history` — "Ordered user and assistant text messages only; omitted or empty means no history."; `current_message` — "One user text message with at least one non-whitespace character." Preserve order and prevent caller messages from replacing the configured prompt; defer the remaining unsupported AG-UI input checks to T025
- [ ] T012 [US1] Implement the request-scoped model/AG-UI streaming adapter in `muchabo-backend/muchabo/chat_runtime.py`, using configured model, per-run instructions and temperature, no tools or checkpointer, and clean upstream cancellation on disconnect
- [ ] T013 [US1] Register `POST /public/chatbots/{chatbot_id}/runs` in `muchabo-backend/muchabo/app.py` with explicit anonymous context, selected-configuration injection and SSE lifecycle per `specs/002-minimal-agent-runtime/contracts/chat-runtime.md`; keep conversation and protocol metadata request-scoped
- [ ] T014 [US1] Run `uv run --frozen pytest test/test_chat_contract.py test/test_chat_history.py test/test_chat_streaming.py test/test_model_integration.py` from `muchabo-backend/`, including the gated real-socket test in `muchabo-backend/test/test_chat_streaming.py`; fix failures without weakening assertions

**Checkpoint**: A controlled selected configuration produces a truly incremental, stateless response. This MVP is not safe for public deployment until US2 and US3 are complete.

## Phase 4: User Story 2 — Use the chatbot's configuration or a visible fallback (P1)

**Goal**: Perform one admin-selected configuration lookup per admitted request and visibly identify every fallback before response text.

**Independent test**: With a controlled admin service, compare a successful lookup with unavailable, 404, 401/403, timeout and malformed responses; inspect selected model settings and notice ordering, including when the default model is unavailable.

### Tests for User Story 2

- [ ] T015 [P] [US2] Add failing admin-consumer contract tests in `muchabo-backend/test/test_admin_configuration.py` for one UUID GET, unchanged admin-selected configuration regardless of versions, ignored extra/tool fields, 2-second overall deadline, cancellation, network failure, 404/401/403/other non-2xx, malformed JSON, missing fields, empty model, non-string prompt, boolean/non-finite temperature and empty prompt acceptance, following `specs/002-minimal-agent-runtime/contracts/admin-configuration.md`
- [ ] T016 [P] [US2] Add failing end-to-end fallback tests in `muchabo-backend/test/test_configuration_fallback.py` for each failure category, no notice on usable admin configuration, `configuration_fallback` after `RUN_STARTED` and before text, fixed fallback prompt/temperature with deployed default model, and fallback followed by failure when default connection/model is missing

### Implementation for User Story 2

- [ ] T017 [US2] Implement effective configuration in `muchabo-backend/muchabo/agent_config.py` with these exact field rules from `specs/002-minimal-agent-runtime/data-model.md`: `model_name` — "Non-empty model identifier from admin or the deployed default model setting."; `prompt` — "String from admin; built-in fallback is `You are a helpful assistant. Answer clearly and concisely. If you do not know, say so.`"; `temperature` — "Finite number from admin; fallback is `0.2`."; `source` — "Request-scoped `admin` or `default`; only `default` is signaled to callers." Reject booleans as temperatures and allow an admin-supplied empty prompt
- [ ] T018 [US2] Implement the temporary admin GET adapter in `muchabo-backend/muchabo/admin_config.py` using the lifespan-scoped client, operator-controlled UUID URL template, finite timeouts and a 2-second overall deadline; use returned configuration without version selection, default on all lookup failures, and propagate cancellation without logging raw bodies or secrets
- [ ] T019 [US2] Wire one lookup per valid admitted run and emit the exact fallback `CUSTOM` event specified in `specs/002-minimal-agent-runtime/contracts/chat-runtime.md` before any model text in `muchabo-backend/muchabo/app.py` and `muchabo-backend/muchabo/chat_runtime.py`, including when default generation fails
- [ ] T020 [US2] Run `uv run --frozen pytest test/test_admin_configuration.py test/test_configuration_fallback.py test/test_chat_history.py` from `muchabo-backend/` and verify `specs/002-minimal-agent-runtime/contracts/admin-configuration.md` describes the real admin endpoint as proposed, not implemented

**Checkpoint**: The returned admin configuration is used as-is or the shared fallback is announced before text; admin access denial does not disclose protected configuration or establish authorization.

## Phase 5: User Story 3 — Operate the public runtime safely (P2)

**Goal**: Reject invalid or excessive requests before upstream calls, enforce a safe source-address limit, and return sanitized stream failures.

**Independent test**: Submit invalid requests and 21 requests within one rolling minute; simulate generation failures before/after text and incomplete finishes, and verify actionable errors without upstream calls on rejection or leaked secrets.

### Tests for User Story 3

- [ ] T021 [P] [US3] Add validation contract tests in `muchabo-backend/test/test_chat_validation.py` for missing UUID, missing/invalid messages, non-user final message, unsupported system/developer/tool/unknown roles, tool calls, multimodal content and nonempty state/tools/context/forwardedProps; assert actionable 422 and no admin/model calls, demonstrate failures for behavior not yet implemented, and keep the basic validation and accepted-default regression tests from `muchabo-backend/test/test_chat_contract.py` passing
- [ ] T022 [P] [US3] Add failing rolling-limit behavior tests in `muchabo-backend/test/test_rate_limit.py` for 20 admissions then 429 with `Retry-After` and no admin/model call, rolling cutoff and expiry, atomic concurrent admission, admitted upstream failures counting, idle-key cleanup without active quota eviction and independent peers; add real-server tests in `muchabo-backend/test/test_rate_limit_proxy.py` for one-worker local startup, untrusted forwarding-header spoofing and an explicitly trusted proxy conveying a sanitized client address
- [ ] T023 [P] [US3] Add failing provider/stream failure tests in `muchabo-backend/test/test_chat_failures.py` for failure before text, failure after partial text, missing terminal finish reason and `length` truncation; assert generic actionable `RUN_ERROR`, no `RUN_FINISHED`, and no credential, upstream body, exception, stack trace or internal detail in response or captured logs
- [ ] T024 [P] [US3] Add failing local-settings integration tests in `muchabo-backend/test/test_local_configuration.py` that load a temporary `.env`, use its service URL/default model/credential with a controlled provider, and verify secrets never appear in fallback, error or successful output

### Implementation for User Story 3

- [ ] T025 [US3] Add the remaining raw AG-UI subset validation and actionable 422 responses before admin/model calls in `muchabo-backend/muchabo/chat_input.py` and `muchabo-backend/muchabo/app.py`, preserving T011's basic validation and accepting the pinned client's supported `protocolVersion` and empty default fields
- [ ] T026 [US3] Implement an atomic per-source rolling limiter in `muchabo-backend/muchabo/rate_limit.py`: monotonic timestamps, 20 admissions per 60 seconds, prune timestamps at or before cutoff, count admitted failures, expire idle keys without evicting active quotas, and calculate `Retry-After`
- [ ] T027 [US3] Apply the limiter before admin lookup in `muchabo-backend/muchabo/app.py`, reject with 429 and `Retry-After`, and configure `muchabo-backend/main.py` and the documented local server invocation to ignore forwarded addresses by default; accept a sanitized client address only from an explicitly trusted immediate proxy, with trusted server configuration and bypass prevention verified at deployment
- [ ] T028 [US3] Sanitize SDK/provider errors and logs in `muchabo-backend/muchabo/chat_runtime.py`: require a terminal finish reason, treat truncation including `length` as failure, emit actionable generic `RUN_ERROR` even after partial text, never emit success for failed runs, and propagate disconnect cancellation
- [ ] T029 [US3] Run `uv run --frozen pytest test/test_chat_contract.py test/test_chat_validation.py test/test_rate_limit.py test/test_rate_limit_proxy.py test/test_chat_failures.py test/test_local_configuration.py test/test_chat_streaming.py` from `muchabo-backend/`; verify rejected requests cause no upstream calls and `muchabo-backend/test/test_rate_limit_proxy.py` covers trusted and untrusted proxy paths

**Checkpoint**: All specified anonymous input, rolling-limit, secret-redaction and incomplete-stream failure behavior is covered before public release.

## Final Phase: Polish & Cross-Cutting Concerns

- [ ] T030 [P] Update `muchabo-backend/README.md` and the local server invocation in `specs/002-minimal-agent-runtime/quickstart.md` with local `.env` settings, provider finish-reason requirement, proposed admin contract and generated-client follow-up, fallback-on-denial tradeoff, no persistence/tools, accessible consumer notice/error obligations, safe no-proxy local startup, inbound trusted-proxy configuration, bypass prevention, and the verified topology/shared-gateway deployment gate
- [ ] T031 Add a separately provisioned pinned `@ag-ui/client` `HttpAgent` 1.0.5 interoperability check in `muchabo-backend/test/ag_ui_client_check/` and its execution instructions in `muchabo-backend/README.md`: verify `protocolVersion`, empty defaults, multi-turn history, custom-event subscription before text, completion, `onRunErrorEvent`, 422, 429 and disconnect against a running backend; do not change the frontend
- [ ] T032 Run the `muchabo-backend/` checks `uv run --frozen ruff format --check .`, `uv run --frozen ruff check .`, `uv run --frozen ty check`, and `uv run --frozen pytest`, including `muchabo-backend/test/test_app.py`; resolve failures and report any missing lockfile or incompatible environment
- [ ] T033 Execute the separately provisioned client check from `muchabo-backend/test/ag_ui_client_check/` and the controlled acceptance matrix in `specs/002-minimal-agent-runtime/quickstart.md`; record results for ten streams, four fallback categories, negative/incomplete-stream cases and timing without secrets
- [ ] T034 Perform the opt-in real-provider fallback/streaming smoke test in `specs/002-minimal-agent-runtime/quickstart.md` only with a separately provisioned service and credentials; report it as unverified if unavailable, and never commit `.env` or credentials
- [ ] T035 Have two reviewers independently check fallback identification and actionable invalid-request retry guidance against `specs/002-minimal-agent-runtime/spec.md` SC-005, and record any missing reviewer or failed scenario
- [ ] T036 Review `muchabo-backend/README.md`, `specs/002-minimal-agent-runtime/contracts/` and `specs/002-minimal-agent-runtime/quickstart.md` for consistent field meanings, proposed admin status, accurate references and formatting; review the implementation diff for constitution compliance and absence of frontend, tools, tracing or persisted conversation changes
- [ ] T037 Before exposing a deployment, use the checklist in `specs/002-minimal-agent-runtime/quickstart.md` to verify actual worker/replica counts and ingress paths with the infrastructure owner, and verify a trusted shared gateway enforces the same rolling limit if the topology requires it; test the local deployment configuration and record external evidence when available, blocking that deployment if topology, required shared enforcement, trusted proxy handling or bypass prevention cannot be verified

## Acceptance and Edge-Case Traceability

| Coverage | New or existing behavior tests and execution |
| --- | --- |
| US1 scenarios 1–4; FR-001/002/004/006/007; SC-001 | `test_chat_contract.py`, `test_chat_history.py`, `test_chat_streaming.py`, `test_model_integration.py`; run T014. T009 gates chunk two until the client observes chunk one on a real socket, checks ten runs and disconnect cleanup. |
| US2 scenarios 1–4; FR-003/004/005; SC-002 | `test_admin_configuration.py`, `test_configuration_fallback.py`, `test_chat_history.py`; run T020. Explicitly cover unavailable, 404, 401/403, timeout, malformed/invalid fields, empty prompt, returned version and ignored tools. |
| US3 scenarios 1–5; FR-008/009/010/011; SC-003 | `test_chat_validation.py`, `test_rate_limit.py`, `test_chat_failures.py`, `test_local_configuration.py`, `test_chat_streaming.py`; run T029. Cover invalid input, rolling/concurrent limits, proxy spoofing, `.env`, redaction, missing finish and `length`. |
| Spec edge cases 1–8; FR-012 | T008–T009, T015–T016, T021–T024 cover malformed versus unknown UUID, config constraints, unavailable default, empty history and forbidden roles, disconnect/no recovery, incomplete streams, rejected upstream calls and denial fallback; T030/T036 verify unchanged field meanings and deployment tradeoffs. Execute via T014, T020, T029 and T032. |
| SC-004/005 and consumer compatibility | T009/T014 cover controlled first-segment timing; T031/T033 cover the pinned official consumer; T035 records two independent human reviews. T034 is a separate opt-in live-provider smoke test, not a substitute for automated tests. |
| Existing app behavior and module quality | `muchabo-backend/test/test_app.py` remains passing through T006 and T032; T032 runs the complete affected-module test and quality suite. |

## Dependencies & Execution Order

- Phase 1 precedes Phase 2; Phase 2 precedes all stories. T001 may reveal missing generated client or integration coordination; report blockers rather than inventing an existing endpoint.
- US1 establishes the streamed endpoint. US2 depends on US1's endpoint and model adapter. US3 integrates validation and rate limiting into that endpoint and its error adapter; its test design can begin after Phase 2, but implementation must integrate with US1/US2. US2 and US3 are separately verifiable with controlled services, not independent deployment prerequisites.
- `Setup → Foundation → US1 → US2 → US3 → Polish` is the safe integration order. Do not expose a deployment until US3, module quality gates and T037's deployment verification complete; T037 does not block local development.
- Within each story, write and observe failing tests first; create models before adapters, adapters before route integration, then run that story's verification task. Do not run tasks marked `[P]` in parallel if they share a modified file or an unmet prerequisite.

## Parallel Examples

- **US1**: After the foundation, T007, T008, T009 and T010 can be authored concurrently in their separate test files; implement T011–T013 in dependency order.
- **US2**: After US1, T015 and T016 can be authored concurrently; T017 precedes T018 and T019.
- **US3**: After US1, T021 can reuse its passing validation tests. T022, T023 and T024 can be authored concurrently after the foundation; T026 precedes T027, and coordinate changes to `app.py` and `chat_runtime.py` after US2.
- **Polish**: T030 can be drafted alongside story implementation; serialize it with T031, which also edits `muchabo-backend/README.md`.

## Implementation Strategy

1. Complete setup and foundation, then deliver US1 with controlled config/model fixtures as an internal MVP; verify true incremental streaming and stateless history before continuing.
2. Add US2's real lookup adapter and visible shared fallback, test success and each failure mode independently.
3. Add US3's request validation, rate limiting and sanitized incomplete-stream handling before exposing the endpoint publicly.
4. Finish full module checks, official-client interoperability, two-reviewer acceptance and the separately provisioned live smoke test; explicitly report unavailable external checks rather than claiming they passed.
