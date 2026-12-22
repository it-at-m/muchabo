# Implementation Plan: Minimal Agent Runtime

**Branch**: `45-backend-core-runtime` | **Date**: 2026-12-03 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/002-minimal-agent-runtime/spec.md`

## Summary

Add a model-only, anonymous AG-UI streaming endpoint to `muchabo-backend/`. For each validated request, look up the admin-selected configuration by chatbot UUID. Use its model, prompt and temperature, or a visibly announced shared default on any lookup failure. Forward caller-supplied history to an OpenAI-compatible service without persistence. Separate the request, admin-lookup and model adapters sufficiently to test them without implementing future tools, storage, tracing or rate limiting. See [research.md](research.md), [data-model.md](data-model.md) and [contracts/](contracts/).

## Technical Context

**Language/Version**: Python 3.14.4 (`muchabo-backend/.python-version`; project requires Python >=3.14).

**Primary Dependencies**: Existing FastAPI, HTTPX, Pydantic Settings and Uvicorn; add `pydantic-ai-slim[openai,ag-ui]==2.78.0` and lock compatible transitive dependencies during implementation. Verify adapter and Python 3.14 compatibility in the actual environment. No tool dependencies for this slice.

**Storage**: No persistent runtime conversation history or retrieval for later chat requests in this release. A conversation checkpointer may be specified separately in a future feature.

**Testing**: Existing pytest, pytest-asyncio, HTTPX and coverage; controlled admin/model services, a gated two-chunk streaming test and real network streaming for timing/disconnect, plus an opt-in real model smoke test. `uv run --frozen` requires the existing lockfile to be updated when dependencies change.

**Target Platform**: Existing Linux container or local development; no runtime rate-limiting topology constraint.

**Project Type**: Backend web service; only `muchabo-backend/` changes in implementation.

**Performance Goals**: In a controlled model-service fixture, first text within 5 seconds in at least 9/10 requests; every response emits text before completion. Not an external model latency SLA.

**Constraints**: `/public/**`; no runtime rate limiting in this release; admin lookup overall deadline of 2 seconds; anonymous context; no caller-selected system prompt; safe errors; `.env` for local model settings; user-visible fallback for *all* lookup failures, including authorization failures. Require a model service that sends a terminal finish reason; missing or truncation reasons such as `length` cannot be reported as successful completion. Never log credentials or secrets.

**Scale/Scope**: Single configured model service, one requested chatbot per run, transient caller-supplied history. No tools, conversation persistence, frontend or admin API changes, model catalog management, rate limiter, or distributed enforcement in this slice.

**External deployment choices**: Model address, model name and credentials are supplied by the operator. The admin OpenAPI specification and `ChatbotConfigController` include `GET /chatbots/{chatbotId}/configuration`, returning the model, prompt, temperature and extra tool metadata. This operation requires a bearer token with a `reader` or `writer` role. The runtime intentionally has no admin-token setting in this slice; it uses an operator-controlled URL template and temporary HTTPX adapter, and 401/403 selects the shared fallback. A deployment gateway may inject the required service identity; otherwise successful live admin selection requires separately scoped authentication work. The generated Python admin client is absent from this checkout, and regeneration/replacement is deferred until runtime service authentication is agreed. Do not edit generated code manually. Spec Kit's setup reports `002-minimal-agent-runtime` as its feature identifier; it is not the Git branch.

## Constitution Check

| Principle | Initial gate and post-design review |
| --- | --- |
| I. Simplicity | PASS: use the project's selected agent framework and existing HTTP client; a small explicit fallback serves current requirements. No tracing, speculative tool engine, state store, rate limiter or frontend. |
| II. Testing and Behavior | PASS for design: each scenario and important edge case maps to automated behavior checks below. Implementation is not yet tested; affected module checks must pass before commit/PR. |
| III. Independent Modules | PASS: only runtime implementation changes; admin configuration is consumed via a documented public interface rather than Java internals. Admin service and frontend contract coordination are required. |
| IV. Accessibility | PASS for this backend slice: fallback and errors are text, actionable and not color-dependent; no interactive UI is introduced. Frontend rendering remains separate work. |

**Security**: Requests remain explicitly anonymous and this release does not rate-limit them. Protocol metadata such as `threadId` is caller-controlled and is not an identity or abuse-control boundary. Operators should assess abuse and model-cost exposure before public exposure and may provide external traffic controls. Use only operator-configured upstream addresses/credentials; prevent caller control of admin/model URLs. Return sanitized failures and no secrets, raw upstream bodies or stack traces; override or sanitize the SDK default that emits raw exceptions. Do not log credentials, secrets, raw upstream bodies or exception details. The explicitly requested fallback on access denial must be recorded as a security tradeoff: it does not grant access to the denied configuration and does not confirm chatbot existence or authorization. Frontend consumers must subscribe to and render the fallback custom event; the backend alone cannot render it.

**Public exposure note**: The runtime does not provide rate limiting or other abuse/cost controls. Before exposing it publicly, the deployment owner should assess the risk and decide whether external protections such as gateway limits, authentication or quotas are required. This feature does not prescribe a specific external control or deployment topology.

### Acceptance-to-test mapping

| Specification coverage | Required automated behavior checks |
| --- | --- |
| Story 1 scenarios 1–4; FR-001/002/004/006/007 | AG-UI request/response contract; usable admin configuration applied; ordered user/assistant context and final message reach the model; no stored history. For Story 1 scenario 1 and SC-001, pause a controlled model between two chunks; assert the client receives the first chunk before releasing the second, then assert completion. Also verify real socket streaming produces text before completion. |
| Story 2 scenarios 1–4; FR-003/004/005 | UUID used in admin GET; admin-selected config used unchanged; separately simulate timeout, connection failure, non-2xx including 404/401/403, malformed JSON and invalid fields; each emits fallback first with fixed prompt/temperature and default model. No runtime version selection or tool execution. |
| Story 3 scenarios 1–4; FR-008–011 | Invalid UUID/message/roles rejected without upstream model call; local settings and secret redaction; failures before and after first text, including clean EOF without a finish reason and a terminal `length` reason, produce terminal error not success. |
| Edge cases and FR-012 | Missing default service settings yield fallback indication then failure; empty history works, caller system roles rejected; disconnect cancels/closes upstream; independent runs do not recover state; documented extensions preserve field meanings. |
| SC-001–005 | Ten controlled successful streams; gated two-chunk incremental-delivery test tied to Story 1 scenario 1; four fallback categories; full negative matrix including truncation; first-segment timing over ten runs; two-person acceptance review of notice and actionable errors. The reviewer exercise and real-service smoke tests supplement, not replace, automated tests. |

Run from `muchabo-backend/`: `uv run --frozen ruff format --check .`, `uv run --frozen ruff check .`, `uv run --frozen ty check`, and `uv run --frozen pytest`. The controlled-model test must gate the second chunk on observing the first at the client; also verify live streaming with an actual loopback server, since an in-process ASGI transport alone may buffer the response and cannot prove incremental delivery or disconnect behavior. Execute a separately provisioned live-provider smoke test without committing credentials.

### Scope and Simplicity Review

- **Not built**: Tools/MCP, tracing, a conversation checkpointer or persistent chat history, frontend changes, admin management/API changes, rate limiting, and provider management.
- **Simplest maintainable approach**: One runtime endpoint, one thin admin client, request-scoped configuration and history, and the existing settings mechanism. Defer traffic-control design to a separate feature.
- **Added complexity**: See Complexity Tracking; each addition fulfills a current external interface or safety requirement.

## Project Structure

### Documentation (this feature)

```text
specs/002-minimal-agent-runtime/
├── spec.md
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
└── checklists/requirements.md
```

### Source Code (repository root)

```text
muchabo-backend/
├── muchabo/              # existing app and settings; add focused runtime adapters here
├── test/                 # contract, behavior and streaming tests
├── pyproject.toml        # exact direct dependencies
├── uv.lock               # resolved graph, updated with dependency changes
├── README.md             # configuration, public access and deployment limits
└── main.py               # existing entry point
```

**Structure Decision**: Keep runtime implementation and its tests within `muchabo-backend/`; do not import another module's private classes. Exact file names can follow the simplest implementation that meets the contracts.

## Complexity Tracking

| Added Complexity | Why Needed | Simpler Alternative Rejected Because |
| --- | --- | --- |
| Pydantic AI with the required model and AG-UI support | Project-selected agent framework and real streaming model/interface requirements. | Existing HTTPX alone does not provide the chosen agent and protocol integration. |
| Temporary HTTPX admin lookup adapter with request-scoped default | Per-chatbot configuration and fallback on all lookup errors. The existing admin operation requires a bearer role; this feature has no admin-token setting, and the generated client is absent, so client adoption waits for separately agreed runtime service authentication. | Hardcoded-only behavior would not attempt the required lookup; adding admin credentials would expand this feature's settings and security scope. |
| Real-socket streaming tests | Prove actual incremental delivery and disconnect cleanup. | Buffered in-process tests cannot demonstrate network streaming. |
