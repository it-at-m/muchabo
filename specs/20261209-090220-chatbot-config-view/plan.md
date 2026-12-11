# Implementation Plan: Chatbot Configuration View

**Branch**: `4_view_chatbot_config_2` | **Date**: 2026-12-09 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/20261209-090220-chatbot-config-view/spec.md`

The setup script's `BRANCH` value was `20261209-090220-chatbot-config-view`, the explicitly selected feature directory name; `git branch --show-current` identifies the actual branch above. No branch was created or switched by planning.

## Summary

Provide an authenticated admin-backend interface for configuration creation, retrieval, editing, activation, inactive deletion and tool-assignment management. Store an explicit active flag, guard one active configuration per chatbot with a PostgreSQL partial unique index, and serialize competing updates using a chatbot-row lock. Preserve existing domain validation and document the runtime-facing lookup without changing other modules. See [research.md](research.md), [data-model.md](data-model.md) and [contract](contracts/admin-chatbot-configuration.md).

## Technical Context

**Language/Version**: Java 25, Maven (`admin-backend/pom.xml`).

**Primary Dependencies**: Spring Boot 4.1.1 Web MVC, Data JPA, Security/OAuth2, validation, Flyway, Springdoc; existing MapStruct and Lombok. No new dependency planned.

**Storage**: PostgreSQL; Flyway-managed schema; existing `chatbot_config`, `chatbot_tool`, `chatbot`, `model`, `mcp_tool` and `mcp_server` tables.

**Testing**: Spring Boot Test, JUnit, Testcontainers/PostgreSQL, ArchUnit and JaCoCo; Maven Spotless, PMD, SpotBugs/Find Security Bugs. Migration tests explicitly run Flyway rather than relying on Hibernate `create-drop`.

**Target Platform**: Server-side JVM in the existing admin deployment; local profile uses port 8086, PostgreSQL and an OAuth2 identity provider.

**Project Type**: Backend web service.

**Performance Goals**: The spec sets correctness and controlled task-completion targets, not a numerical throughput or latency objective; avoid inventing production capacity requirements.

**Constraints**: Backend-only; authenticated role-based access; explicit one-active-per-chatbot selection, transactional concurrent safety, no added nonempty-text or temperature-range rule; retain duplicate version labels and existing data. JSON numeric representation is finite only.

**Scale/Scope**: One admin module; complete configuration list per chatbot, with no specified pagination or scale target; runtime and frontend changes are follow-up work.

## Constitution Check

**Pre-research gate: PASS. Post-design gate: PASS**, conditional on implementing the verification and coordination obligations below; no constitutional exceptions or prohibited deviations identified.

| Principle | Assessment and verification |
|-----------|-----------------------------|
| I. Simplicity | Reuse existing stack, entities, assignment constraints and roles. One migration/index and parent lock address explicit selection and race safety; no speculative release workflow or dependency. |
| II. Testing and Behavior | The behavior-test matrix below maps all scenarios and important edge cases. Run `mvn spotless:check` and configured static analyzers before commits and `mvn clean verify` before a PR. Schema/race checks use real PostgreSQL and separate transactions. |
| III. Independent Modules | Changes stay in `admin-backend/`. The [contract](contracts/admin-chatbot-configuration.md) is the documented interface; coordinate service identity, OpenAPI generation and eventual client/adapter use with `muchabo-backend/` without importing private implementations. |
| IV. Accessibility | No interactive frontend is introduced. Safe, understandable API error messages are specified; any future screen is a separate feature and must meet keyboard and assistive-technology requirements. |

**Security context**: JWT authentication, existing reader/writer method authorization, no public configuration lookup, no secrets or internal errors in responses. Confirm CSRF behavior with the real filter chain and narrowly document any necessary exception. The existing optional permission-based profile is not assumed to provide the reader/writer roles; deployments must provision compatible authorities and verify that profile before relying on it.

**Interface coordination**: Generate the admin OpenAPI from the running application using its README; review the spec artifact and notify consumer maintainers. The runtime proposal uses the same active lookup shape but is not yet an agreed live integration. Client regeneration/runtime changes are outside this feature. No bot evaluation is applicable: this feature neither executes models/tools nor changes conversational behavior.

### Behavior Test Mapping

Each numbered scenario in [spec.md](spec.md) is covered below; tests assert observable HTTP and database outcomes, not only internal method calls.

| Scenarios / edge cases | Required automated behavior coverage |
|------------------------|--------------------------------------|
| Story 1 scenarios 1–4; empty/no-active chatbot, retrieval failure | Authenticated active-view contract: exact fields/tool states and correct owner; unknown chatbot vs no active vs denied vs injected retrieval failure; no protected data on denial or partial success. |
| Story 2 scenarios 1–7; duplicate labels, invalid references, editable versions | Create inactive/empty tools; list all including duplicate labels and empty list; detail; update preserving ID/time; empty strings and numeric values outside conventional ranges; reject missing/overlong version and missing references; no writes without authorization. |
| Story 3 scenarios 1–5; atomic replacement and failures | Select and reselect; ownership rejection; inactive delete with cascades; active delete conflict; simultaneous activations with independent transactions and barriers. Add activation-vs-deletion and activation-vs-edit races and forced rollback, asserting final active read and at-most-one invariant. |
| Story 4 scenarios 1–5; inactive duplicate and no tools | Create active assignment; change only selected assignment; reject duplicate including inactive and concurrent duplicate; remove without deleting related records; unknown/misowned references; empty assignments. |
| Migration and data boundaries | Upgrade populated V003 schema: old configurations inactive, unique partial index rejects direct duplicate active rows and permits independent chatbots; test non-finite stored temperature gives safe failure, and test assignment cascades. |
| Cross-cutting scope and security | Real security filter tests for anonymous, reader, writer, unauthorized writes and CSRF; OpenAPI contract/error tests; review that frontend, runtime, catalogue management and execution are not added (FR-013). |

### Scope and Simplicity Review

- **Not built**: Visual screen, runtime/client changes, chatbot/model/tool/server catalogue management, tool execution, immutable release history or automatic activation.
- **Simplest maintainable approach**: Existing MVC/service/JPA layers and database constraints, plus a partial index and a single consistent per-chatbot lock protocol.
- **Added complexity**: Concurrency protection is required by FR-009 and the active-delete rule; see Complexity Tracking.

## Project Structure

### Documentation (this feature)

```text
specs/20261209-090220-chatbot-config-view/
├── spec.md
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/admin-chatbot-configuration.md
└── checklists/requirements.md
```

`tasks.md` is a later phase and is not created by planning.

### Source Code (repository root)

```text
admin-backend/
├── src/main/java/de/muenchen/oss/muchabo/
│   ├── chatbot/             # Existing entities; new configuration management layers and DTOs
│   ├── mcp/                 # Existing tools and assignments
│   ├── model/               # Existing model entity
│   ├── security/            # Existing authority conventions
│   └── common/              # Existing shared error conventions
├── src/main/resources/db/migration/schema/  # New versioned migration
├── src/test/java/de/muenchen/oss/muchabo/  # Behavior, API and PostgreSQL integration tests
└── api-spec/admin-backend.yaml  # Generated from the running backend, never edited manually
```

**Structure Decision**: Place the new management service near the existing chatbot domain; reuse model and MCP entities through the admin module's own repositories. Keep contract documentation in this feature directory and generated OpenAPI in its established location.

## Complexity Tracking

| Added Complexity | Why Needed | Simpler Alternative Rejected Because |
|------------------|------------|--------------------------------------|
| Partial unique index and transactional per-chatbot lock, including explicit flush | Guarantee at-most-one active selection and prevent activation/edit/deletion races, including when no selection exists. | A flag or application-only check cannot guarantee uniqueness under concurrent transactions; a nullable parent reference adds a circular ownership constraint and migration/mapping complexity. |
