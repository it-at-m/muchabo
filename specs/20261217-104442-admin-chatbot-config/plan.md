# Implementation Plan: Admin Chatbot Configuration View

**Branch**: `4_view_chatbot_config_frontend` | **Date**: 2026-12-17 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/20261217-104442-admin-chatbot-config/spec.md`

## Summary

Add a reader-accessible administration view for finding a chatbot by list or UUID and inspecting configurations; writers can create, edit, activate and delete inactive configurations and manage existing tool assignments. Add the missing read-only chatbot catalogue interface and enforce the newly requested 0–1.0 inclusive temperature range on configuration writes in `admin-backend/`. Publish the changed OpenAPI contract and coordinate affected consumers. Verify real gateway bearer-token forwarding before the read-only MVP; if absent, configure the existing gateway's OAuth2 token relay for its backend route rather than bypassing authorization.

## Technical Context

**Language/Version**: TypeScript 6, Node.js `>=26.13 <27`, npm `>=11.20 <12`; backend Java 25 and Maven.

**Primary Dependencies**: Existing Vue 3, Vue Router, Vuetify, Pinia, Vue I18n, OpenAPI Generator; Spring Boot Web, Data JPA, Security and Springdoc. No new package is planned.

**Storage**: Existing PostgreSQL chatbot, model, configuration, tool and assignment records; no schema change or automatic data migration. Previously stored finite out-of-range temperatures remain readable and unchanged until explicitly corrected. Frontend holds transient view/draft state only.

**Testing**: Vitest, Vue Test Utils and jsdom for frontend behavior; Spring Boot tests, mocked JWT and PostgreSQL Testcontainers for backend behavior, security and OpenAPI; real local gateway/browser smoke checks and 10-person usability checks separately.

**Target Platform**: Authenticated browser admin application and existing admin service, locally using the Podman stack and OAuth2 gateway.

**Project Type**: Four-module system; this change affects the admin frontend and admin backend, with possible local `stack/` gateway route configuration for bearer-token relay. The runtime modules are unchanged.

**Performance Goals**: No new latency or capacity target specified; meet SC-001–SC-005 through verified correctness and completion rates. Catalogue and configuration lists return complete sets, following the current scope; no unsupported scale guarantee is inferred.

**Constraints**: Read/write role enforcement at backend and UI; textual, keyboard-accessible state and errors; no manual edits to generated OpenAPI/client; preserve active/assignment invariants. Create and full-update temperatures must be finite, representable and within 0–1.0 inclusive; compare original decimal input before binary rounding. Browser auth must propagate the authenticated identity to the bearer-only backend without exposing tokens in browser storage.

**Scale/Scope**: One admin view, one read-only chatbot-list interface and existing configuration operations. Model/tool catalogue management, pagination, runtime changes and tool execution are excluded.

## Constitution Check

**Pre-research gate: PASS.** **Post-design gate: PASS**, subject to executing the tests and interface coordination below. No constitutional exception is required.

| Principle | Design and verification |
|-----------|-------------------------|
| I. Simplicity | Reuse existing components, roles, operations and generators. One missing read-only endpoint and tightened temperature validation are required; no new dependency, domain migration or speculative catalogue management. |
| II. Testing and Behavior | Map all scenarios and important edge cases below to observable frontend and backend tests. Run the affected modules' full checks; separately perform actual gateway authentication and human usability checks. |
| III. Independent Modules | Only documented OpenAPI crosses admin modules. Regenerate backend specification from controllers and DTOs, then regenerate the frontend client. Coordinate the backward-incompatible write constraint with all admin-service writers and backend deployment before enabling the view. Runtime modules remain unchanged; existing configuration reads retain their behavior. |
| IV. Accessibility | Keyboard-operable, meaningfully named controls; localized textual status/errors independent of color; validate keyboard and accessible names in component and browser checks. |

**Security context**: Readers and writers can read; only writers can mutate. Add `GET` and `HEAD /chatbots` filter rules plus method security, keep backend authorization authoritative, and test unauthenticated, wrong-role, reader and writer identities through the real filter chain. Frontend role checks do not substitute for service security. `ApiFactory` sends same-origin credentials and CSRF headers but not a bearer token; check the actual gateway session, token relay, audience and role propagation, and configure the existing gateway backend route if needed. Set the non-secret build-time `VITE_ADMIN_ROLE_CLIENT_ID` to the same client ID as backend `refarch.security.client-id`; `userinfo.ts` must read only that `resource_access` entry, fail closed with no roles when configuration or entry is missing, and never use the first map entry as a fallback. Test multiple entries, absent configuration/entry and reader/writer roles. Never globally disable CSRF or log or persist tokens in browser storage. The optional backend permission profile needs explicit deployment verification because it does not automatically provide these roles.

### Acceptance and behavior-test mapping

| Spec coverage | Required automated behavior checks |
|---------------|------------------------------------|
| US1 scenarios 1–6; FR-001–004 | Frontend route/navigation and both selections; UUID validation, unknown ID, no data/active selection, duplicate/empty labels, details including inactive tools, load/denial states, independent list failure, changed-selection/late-response races. Backend catalogue tests cover all bots including no configs, duplicate names, ordering, empty, storage failure, GET/HEAD authorization and OpenAPI. |
| US2 scenarios 1–7; FR-005–007 | Create inactive empty-tools config; edit active/inactive with identity preserved; valid empty/whitespace text, Unicode code-point boundary, NUL/unpaired surrogate, canonical UUID, temperature bounds 0/1, just-outside values including values rounded to a boundary, empty/non-finite/underflow and unknown model; legacy out-of-range read, unchanged activation and correction; activate and refresh both statuses; failed save/activation remains unsaved. |
| US3 scenarios 1–3; FR-008 | Inactive delete confirmation and cancel, preservation of related records, active deletion explanation and stale activation/deletion conflict with refreshed state. |
| US4 scenarios 1–5; FR-009 | Add, disable, enable and remove assignment by correct IDs; inactive duplicate conflict, unknown tool, failure and preservation of underlying tool/server and other configurations. |
| US5 scenarios 1–3; FR-010–012 | Reader versus writer controls, unauthorized and denied responses, cleared protected data, keyboard operation, accessible names and textual feedback. Backend real-filter security tests and browser gateway smoke check cover enforcement beyond UI hiding. |
| FR-013 and edge cases | Review scope and automated races, independent list failure, stale/missing targets, failed refresh and no unrelated/stale data. Test only rejected stale operations as conflicts: backend accepts some concurrent edits without detection. |

The measurable usability targets require at least 10 real authorized participants; automated behavior checks do not by themselves establish SC-001 or SC-004. Record actual results and failures separately. No bot evaluation or runtime activation is involved.

### Scope and Simplicity Review

- **Not built**: Chatbot/model/tool/server catalogue mutations, catalogue browsing for models/tools, tool execution, runtime integration, pagination, a new role model or optimistic-concurrency protocol.
- **Simplest maintainable approach**: Use a file-based Vue route, existing drawer and role composable, localized Vuetify controls, a read-only DTO endpoint, existing backend operations and generated API clients.
- **Added complexity**: One read-only cross-module endpoint, a tightened write constraint, explicit role-client configuration and potentially a gateway token-relay configuration are justified below. No extra runtime abstraction or dependency is planned.

## Project Structure

### Documentation (this feature)

```text
specs/20261217-104442-admin-chatbot-config/
├── spec.md
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
└── contracts/
    ├── admin-view.md
    ├── chatbot-catalogue.md
    └── configuration-write.md
```

### Source Code (repository root)

```text
admin-frontend/
├── src/routes/                  # protected configuration view
├── src/components/              # navigation, reusable controls / feature components
├── src/api/                     # existing factory and generated client (never hand-edit)
├── src/locales/de.json          # localized labels, feedback and validation
└── tests/                       # Vitest observable behavior tests
admin-backend/
├── src/main/java/de/muenchen/oss/muchabo/chatbot/  # catalogue DTO/controller/service/repository
├── src/main/java/de/muenchen/oss/muchabo/configuration/security/ # GET/HEAD authorization
├── src/test/java/de/muenchen/oss/muchabo/chatbot/  # catalogue contract/security tests
└── api-spec/admin-backend.yaml  # Springdoc-generated interface
stack/docker-compose.yml         # local gateway token relay if verification shows it missing
```

**Structure Decision**: Work within existing admin module boundaries and conventions. Use `src/routes/` file routing and role metadata, `TheNavigationDrawer.vue` for discovery, `useHasAnyRole` for write controls, and the existing `ApiFactory` for generated clients and security headers. Set `VITE_ADMIN_ROLE_CLIENT_ID` via the frontend's build/deployment configuration to the backend role client; a missing value or matching role entry yields no roles. A local gateway configuration adjustment is limited to forwarding the existing authenticated identity on the backend route, if needed; it is not a new auth system.

## Phase 0: Research

Resolved choices and alternatives are recorded in [research.md](research.md). The actual gateway behavior and deployment role mapping are verification obligations, not assumed successes; configure the established token-relay mechanism if the browser session is not propagated. The service currently does not provide lost-update detection, and no such guarantee is added.

## Phase 1: Design

1. Implement and test the authorized chatbot catalogue from [catalogue contract](contracts/chatbot-catalogue.md), regenerate backend OpenAPI then the frontend client, and validate the read-only MVP. Implement and test the bounded writes in [configuration-write contract](contracts/configuration-write.md) for US2, then regenerate both artifacts again in the same order. Other configuration operations retain the existing [configuration contract](../20261209-090220-chatbot-config-view/contracts/admin-chatbot-configuration.md).
2. Implement selection, list/detail and writer workflows from [view contract](contracts/admin-view.md), using the domain and transient states in [data-model.md](data-model.md). Keep confirmed and draft state separate; scope async results to the current selection.
3. Before the read-only MVP checkpoint, verify reader gateway authentication and configured identity roles with real local authentication and apply the existing gateway's backend-route token relay if necessary. After write actions exist, verify writer and unprivileged sessions. Run [quickstart.md](quickstart.md) and all affected-module quality checks. Coordinate the breaking write validation with existing consumers before backend rollout.

## Complexity Tracking

| Added complexity | Why needed | Simpler alternative rejected because |
|------------------|------------|-------------------------------------|
| Read-only chatbot catalogue endpoint and GET/HEAD security rules | The requested list needs an authoritative source for all chatbots, including those without configurations. | Identifier-only entry omits an agreed selection method; frontend-side guesses or database access are incomplete or violate module boundaries. |
| Temperature write restriction and published contract update | The user requires a 0–1.0 inclusive range for configuration writes across clients. | Frontend-only validation leaves the same invalid values writable by other consumers. |
| Explicit non-secret frontend role-client ID | Role selection must match the backend's configured client and fail closed. | Choosing the first client entry makes access depend on unrelated token map ordering. |
| Backend-route token relay if not already supplied by the gateway | The browser uses a gateway session but the service expects a bearer identity; real integration must authenticate without weakening security. | Assuming mocked JWT tests prove forwarding or making the backend anonymous would respectively fail verification or violate authorization. |
