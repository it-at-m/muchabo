# Implementation Plan: Minimal Agent Runtime

**Branch**: `45-backend-core-runtime` | **Date**: 2026-12-03 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/002-minimal-agent-runtime/spec.md`

## Summary

Add a model-only, anonymous AG-UI streaming endpoint to `muchabo-backend/`. For each validated, rate-admitted request, look up the admin-selected configuration by chatbot UUID. Use its model, prompt and temperature, or a visibly announced shared default on any lookup failure. Forward caller-supplied history to an OpenAI-compatible service without persistence. Always attempt Langfuse tracing with approved conversation and execution content, redacting credentials and secrets and grouping turns by a pseudonymous session ID for one Langfuse-secret lifetime. Separate the request, admin-lookup and model adapters sufficiently to test them without implementing future tools or storage. See [research.md](research.md), [data-model.md](data-model.md) and [contracts/](contracts/).

## Technical Context

**Language/Version**: Python 3.14.4 (`muchabo-backend/.python-version`; project requires Python >=3.14).

**Primary Dependencies**: Existing FastAPI, HTTPX, Pydantic Settings and Uvicorn; add `pydantic-ai-slim[openai,ag-ui]==2.78.0` and `langfuse==5.3.0` and lock compatible transitive dependencies during implementation. Verify adapter, telemetry export and Python 3.14 compatibility in the actual environment. No tool dependencies for this slice.

**Storage**: No persistent runtime conversation history or retrieval for later chat requests in this release; transient, expiring per-process rate-limit state. Redacted, content-bearing operational traces and pseudonymous session associations may be retained by the configured Langfuse deployment under its retention policy and are not retrieved as chat history. A conversation checkpointer may be specified separately in a future feature.

**Testing**: Existing pytest, pytest-asyncio, HTTPX and coverage; controlled admin/model services and telemetry exporter, a gated two-chunk streaming test and real network streaming for timing/disconnect, plus opt-in real model and Langfuse smoke tests. `uv run --frozen` requires the existing lockfile to be updated when dependencies change.

**Target Platform**: Existing Linux container or local development; one runtime process per enforcement boundary unless a shared rate limiter is introduced separately.

**Project Type**: Backend web service; only `muchabo-backend/` changes in implementation.

**Performance Goals**: In a controlled model-service fixture, first text within 5 seconds in at least 9/10 requests; every response emits text before completion. Not an external model latency SLA.

**Constraints**: `/public/**`; 20 admitted requests per source address per rolling minute; admin lookup overall deadline of 2 seconds; anonymous context; no caller-selected system prompt; safe errors; `.env` for local model and tracing settings; user-visible fallback for *all* lookup failures, including authorization failures. Always attempt tracing of approved conversation and execution content; redact credentials and secrets, group turns by pseudonymous session within one Langfuse-secret lifetime, and never gate chat on tracing. Require a model service that sends a terminal finish reason; missing or truncation reasons such as `length` cannot be reported as successful completion. Never log credentials or secrets.

**Scale/Scope**: Single configured model service, one requested chatbot per run, transient caller-supplied history. No tools, conversation persistence, frontend or admin endpoint implementation, model catalog management, or distributed operation in this slice. Enforce the single-process deployment restriction rather than claiming a global rate limit across workers.

**External deployment choices**: Model address, model name and credentials are supplied by the operator. Langfuse tracing requires an approved destination, project keys and retention policy; self-hosted instances must be compatible with SDK 5.3.0. The admin endpoint does not yet exist: its documented consumer contract is a proposed integration boundary and requires admin-team coordination, not a claim of an available interface. Check the current admin OpenAPI specification and generated Python client before implementation as required by `muchabo-backend/README.md`; the current specification has no chatbot-configuration lookup. Use a temporary HTTPX adapter and controlled mock for the proposed boundary; failed live lookups use the default. Once the agreed endpoint is implemented and documented, regenerate the admin specification and client and replace the adapter with the generated operation in follow-up work. Do not edit generated code manually. Spec Kit's setup reports `002-minimal-agent-runtime` as its feature identifier; it is not the Git branch.

## Constitution Check

| Principle | Initial gate and post-design review |
| --- | --- |
| I. Simplicity | PASS: use the project's selected agent and tracing platforms and existing HTTP client; a small explicit fallback and limiter serve current requirements. No speculative tool engine, state store or frontend. |
| II. Testing and Behavior | PASS for design: each scenario and important edge case maps to automated behavior checks below. Implementation is not yet tested; affected module checks must pass before commit/PR. |
| III. Independent Modules | PASS: only runtime implementation changes; admin configuration is consumed via a documented public interface rather than Java internals. Admin service and frontend contract coordination are required. |
| IV. Accessibility | PASS for this backend slice: fallback and errors are text, actionable and not color-dependent; no interactive UI is introduced. Frontend rendering remains separate work. |

**Security**: Requests remain explicitly anonymous. Limit by direct peer unless an explicitly trusted proxy supplies the verified client address; ignore untrusted forwarding headers. Trust Uvicorn's `request.client.host` only after configuring its trusted proxy addresses, and prevent bypass of trusted proxies. Use only operator-configured upstream addresses/credentials; prevent caller control of admin/model URLs. Return sanitized failures and no secrets, raw upstream bodies or stack traces; override or sanitize the SDK default that emits raw exceptions. Always attempt telemetry using the allowlist, secret-redaction and export-failure rules in [tracing.md](contracts/tracing.md). Approved messages and generated responses are exported; system prompts and raw caller identifiers are excluded, and configured secrets and recognizable credentials are redacted. Unknown secrets in free text may escape detection. Session correlation uses a keyed pseudonym and secret rotation starts a new group. Operators must review Langfuse access and retention for content-bearing traces. The explicitly requested fallback on access denial must be recorded as a security tradeoff: it does not grant access to the denied configuration and does not confirm chatbot existence or authorization. Frontend consumers must subscribe to and render the fallback custom event; the backend alone cannot render it.

### Acceptance-to-test mapping

| Specification coverage | Required automated behavior checks |
| --- | --- |
| Story 1 scenarios 1–4; FR-001/002/004/006/007 | AG-UI request/response contract; usable admin configuration applied; ordered user/assistant context and final message reach the model; no stored history. For Story 1 scenario 1 and SC-001, pause a controlled model between two chunks; assert the client receives the first chunk before releasing the second, then assert completion. Also verify real socket streaming produces text before completion. |
| Story 2 scenarios 1–4; FR-003/004/005 | UUID used in admin GET; admin-selected config used unchanged; separately simulate timeout, connection failure, non-2xx including 404/401/403, malformed JSON and invalid fields; each emits fallback first with fixed prompt/temperature and default model. No runtime version selection or tool execution. |
| Story 3 scenarios 1–5; FR-008–011 | Invalid UUID/message/roles rejected without upstream model call; 20 admissions then 21st rejection, rolling expiry, concurrency and untrusted proxy spoofing; local settings and secret redaction; failures before and after first text, including clean EOF without a finish reason and a terminal `length` reason, produce terminal error not success. |
| Edge cases and FR-012 | Missing default service settings yield fallback indication then failure; empty history works, caller system roles rejected; disconnect cancels/closes upstream; independent runs do not recover state; documented extensions preserve field meanings. |
| Story 4 scenarios 1–5; FR-013–015 | A controlled exporter receives related run, lookup and model spans with permitted operational metadata and approved conversation/execution content on success, fallback and failure; credentials and secrets are redacted; same-thread turns share a pseudonymous session only within one secret lifetime, and different threads or post-rotation sessions do not; raw caller IDs and exceptions are absent; missing settings and initialization/export failure do not affect response. |
| SC-001–006 | Ten controlled successful streams; gated two-chunk incremental-delivery test tied to Story 1 scenario 1; four fallback categories; full negative matrix including truncation; first-segment timing over ten runs; trace content, secret-redaction, rotation and export-failure checks; two-person acceptance review of notice and actionable errors. The reviewer exercise and real-service smoke tests supplement, not replace, automated tests. |

Run from `muchabo-backend/`: `uv run --frozen ruff format --check .`, `uv run --frozen ruff check .`, `uv run --frozen ty check`, and `uv run --frozen pytest`. The controlled-model test must gate the second chunk on observing the first at the client; also verify live streaming with an actual loopback server, since an in-process ASGI transport alone may buffer the response and cannot prove incremental delivery or disconnect behavior. Execute a separately provisioned live-provider smoke test without committing credentials.

### Scope and Simplicity Review

- **Not built**: Tools/MCP, a conversation checkpointer or persistent chat history, frontend changes, admin management or endpoint, multi-worker rate-limit infrastructure, and provider management. Tracing of approved messages and responses is in scope; system prompts and credentials/secrets are excluded or redacted.
- **Simplest maintainable approach**: One runtime endpoint, one thin admin client, request-scoped configuration and history, the existing settings mechanism, and an atomic in-process rolling limiter. Deploy one worker and one replica for this limit; do not silently offer weaker multi-instance enforcement.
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
| Temporary HTTPX admin lookup adapter with request-scoped default | Per-chatbot configuration and fallback on all lookup errors while the admin endpoint is unavailable; replace with the generated client after the agreed endpoint is documented. | Hardcoded-only behavior would not attempt the required lookup. |
| Atomic rolling limiter and trusted-peer handling | Required anonymous per-source access limit and proxy safety. | Unrestricted or untrusted-header-based access violates the security requirement. |
| Real-socket streaming tests | Prove actual incremental delivery and disconnect cleanup. | Buffered in-process tests cannot demonstrate network streaming. |
| Langfuse SDK and content-bearing telemetry boundary | User-requested tracing of conversation messages, generated responses and execution decisions, with credentials/secrets redacted and content governed by operator retention/access controls. | Logs alone cannot deliver the requested Langfuse traces; unfiltered SDK capture can export system prompts, credentials, secrets or unrelated content. |
