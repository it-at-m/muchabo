# Implementation Plan: Create a Configured Chatbot

**Branch**: `4_view_chatbot_config` | **Date**: 2026-12-01 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/002-create-configured-chatbot/spec.md`

**Status: Design updated; implementation and verification pending.** Reviewed against constitution 3.1.0 on 2026-12-01. The admin backend owns the contract; a pre-existing runtime schema or remote validator is not a prerequisite. Pydantic AI agent mapping, Python CI/container compliance and chat-frontend ESLint are not added as predecessor features; applicable constitutional checks still must pass before merge. `setup-plan.sh` returned `002-create-configured-chatbot` as its feature/branch value; the actual Git branch is `4_view_chatbot_config`. No branch was created or switched.

## Summary

Create a chatbot and one initial configuration atomically, with optional existing tool assignments and retrieval by chatbot ID. Define the authoritative bot-spec DTOs and constraints in the admin backend, validate locally using Spring Bean Validation, expose them through its generated OpenAPI, generate the admin frontend client/types, and add a minimal runtime contract consumer with equivalent validation and cross-side tests. Use Spring MVC, method security, Spring Data, MapStruct and existing entities. No running runtime or remote validation call is required for creation. The contract is new work, not an already implemented capability. See [research.md](research.md).

## Technical Context

**Language/Version**: Java 25 (`admin-backend/pom.xml`); any future runtime work must follow the Python/uv constitution.

**Primary Dependencies**: Spring Boot 4.1.1, Spring MVC, Security, Data JPA, Bean Validation, PostgreSQL, Flyway, MapStruct and springdoc; existing OpenAPI Generator for TypeScript and a generated Python contract model where supported. Runtime uses existing Pydantic facilities; verify generated-model compatibility and add a dependency only if justified and locked.

**Storage**: Existing Flyway-managed PostgreSQL chatbot, configuration, model, MCP tool and assignment tables; no migration assumed.

**Testing**: JUnit, Spring test support, PostgreSQL Testcontainers with Flyway, service-security checks, admin/runtime contract tests and an actual generated TypeScript client against an isolated running provider using shared fixtures; `mvn clean verify`, frontend checks and frozen `uv` runtime checks.

**Target Platform**: Administrative backend behind the RefArch gateway, with Keycloak-authenticated administrative access; local and isolated development profiles retained.

**Project Type**: Administrative web service with generated frontend client and minimal runtime contract consumer; no chatbot runtime endpoint is implemented by this feature.

**Performance Goals**: Specification targets 90% first-attempt completion within five minutes with references prepared; no unsupported throughput or latency targets.

**Constraints**: Atomic persistence; admin-owned DTO/schema and local fail-closed validation with matching runtime enforcement; least-privilege access; no sensitive information in responses/logs; no publication or activation. The runtime must consume the authoritative OpenAPI contract, not maintain a competing schema.

**Scale/Scope**: Create one chatbot with one initial configuration and zero or more tool assignments per request; retrieve chatbot and all its configurations. Model/tool management, publication and chat execution are excluded.

## Constitution Check

*Pre-research and post-design review: conditional, not a demonstrated pass. The design can be developed without completing separate features first; all applicable constitutional requirements and merge checks remain mandatory. No implementation or gate execution is claimed.*

| Gate | Assessment and required resolution |
|---|---|
| Config over code / shared schema | **Planned**: Admin backend owns bot-spec DTOs, validation and OpenAPI; this feature delivers the missing contract and minimal runtime consumer rather than depending on an existing runtime schema. Admin validates locally before acceptance; runtime enforces the same constraints, including rules OpenAPI cannot represent. Both sides run contract tests against the same fixtures; missing/failed local validation fails safely. No remote validator or all-rejecting stub. |
| Fixed admin package | **Working-tree alignment present; verification pending**: Application and entities now use `de.muenchen.oss.muchabo`. The rename and content edits are uncommitted. `mvn -DskipTests compile` and the existing mapper tests passed, but a clean build, component/entity/repository scanning, integration tests and remaining configuration references still require verification; `application-local.yml` retains an old logging namespace. Do not revert or overwrite the migration. |
| MapStruct / governance | **Planned**: Constitution 3.1.0 requires MapStruct-generated DTO/domain mapping wherever supported, separate from validation. The working-tree constitution records its amended version/date; maintainer approval is not established by this review and follows normal governance. |
| Security and privacy | **Action required**: Use method-level `@PreAuthorize`, authenticated gateway and CSRF protections; define and test chatbot permissions for both role and `keycloak-permissions` profiles. The request filter logs usernames when enabled; NFC conversion logs request data, including potentially credentials and prompts, at DEBUG, and the permissions converter logs subjects. Remove or mask sensitive content and test enabled modes. Confirm/establish required isolated `no-security` profile without weakening production or security tests. |
| Simplicity and data | **Conditional**: Built-in Spring/JPA validation, transactions, security, MapStruct and PostgreSQL constraints are preferred. Only add code for observable requirements. Existing model has no active/initial selector; return all configurations. No published version is claimed. |
| Interfaces / docs | **Planned**: Admin DTOs and validation define the authoritative bot-spec contract, exposed by Springdoc OpenAPI; generate the existing admin frontend client/types from it and generate runtime models when supported. Test the actual runtime consumer and the generated frontend client against the provider. The draft DTO's direct mapping to Pydantic AI agent-spec concepts remains to be demonstrated; agent execution is outside this feature. Preserve existing contracts and avoid private cross-component database access. |
| Testing / quality | **Open merge checks**: Map every scenario/edge case below; use real Flyway PostgreSQL integration, role tests, producer/consumer contract tests, Java quality gates, and applicable supply-chain gates. Existing Python CI/container commands do not all use frozen `uv`, and the chat frontend has no configured ESLint check. These may be addressed in separate work and are not feature-start prerequisites, but applicable constitutional checks cannot be waived or reported as passing before merge. No live bot activation occurs; later activation must pass evaluation and use immutable published versions. |
| Runtime, human oversight, observability | **Not implemented here**: No runtime, external tool invocation, approval or handover is added. Tool assignment must not imply execution or override approval policy. Apply structured, privacy-safe admin logs; runtime execution observability remains the runtime's responsibility. |

### Scope and Simplicity Review

- **Not built**: Admin UI, runtime agent execution or runtime loading endpoint, creation or discovery of models/tools, editing/deletion, publication/activation, active-version selection, approvals and conversation state. The minimal runtime contract consumer and generated admin frontend client are included solely to satisfy contract consistency; they do not make a draft executable or published.
- **Simplest maintainable approach**: One controller and one service for the two operations, only needed repositories/DTOs, built-in Bean Validation and transactions, existing OpenAPI generation, frontend generator and runtime Pydantic capabilities. Use MapStruct-generated DTO/domain mappings wherever supported; keep validation, existing-reference lookup and transaction orchestration separate. Resolve references with standard JPA lookups; map responses within transactions because open-in-view is disabled. Do not introduce a remote validator, generic mapper or service framework.
- **Added complexity**: The minimal runtime contract consumer has a present correctness requirement; see Complexity Tracking. Explicit locks and stable-reference guarantees during concurrent changes are not required.

### Verification Traceability

All test names below designate tests to be added; none are claimed to have passed. HTTP and security tests use authenticated principals; persistence tests use PostgreSQL and Flyway, not just the default create-drop profile.

| Spec scenario / edge case | Required verification |
|---|---|
| Story 1.1–1.3 | Create and retrieve integration tests: distinct IDs, persisted model and submitted values, generated timestamp, and empty tools; inspect committed rows. |
| Story 1.4 | Inject a failure after partial persistence/flush and verify rollback of every new row; assert safe error. |
| Story 2.1–2.2 | Create with two tools, omitted/default true and explicit false; retrieve values and verify existing model/tools unchanged. |
| Story 2.3 | Duplicate and nonexistent tools return field/reference errors; assert no new chatbot/config/assignment rows. |
| Story 3.1 | Missing, oversized, nonnumeric, invalid shared-schema and nonexistent model cases; assert safe field errors and no records. |
| Story 3.2–3.4 | Anonymous, no-role, reader-only and writer creation; unauthorized retrieval and authorized unknown-ID retrieval; test actual status/body with method authorization enabled. |
| Mapping and package | Test generated MapStruct request/response and nested mappings, with validation/reference resolution separate; verify migrated component/entity/repository scanning in a clean build and integration tests. |
| Edge: length boundaries | Test 100/101-character names and 20/21-character versions using otherwise schema-valid values. |
| Edge: missing/empty/whitespace/temperature | Test required-field omission, JSON numeric type/coercion, and authoritative schema's valid/invalid blank and temperature fixtures on both sides; do not invent bounds. |
| Edge: duplicate names/version labels | Create same-named chatbots and repeated labels; verify distinct identity and no implied activation. Retrieve a preexisting chatbot with multiple configurations. |
| Edge: references and duplicates | Test missing model/tool and duplicate IDs, as well as rollback on failed persistence. Existing foreign-key and cascade behavior applies; no special guarantee for concurrent reference changes is made. |
| Edge: active default / explicit false | Test omitted, true and false flags, no tools, and unchanged referenced entities; reject explicit null per provisional contract. |
| Edge: unavailable validation | Simulate local validation infrastructure failure, verify safe failure and no rows; no network timeout or 503 is required for the selected local validator. Test admin and actual runtime consumer against the admin-owned contract. |
| Edge: safe failure output | Assert errors and DEBUG logs exclude distinctive prompt, bearer token, cookie and identity values, including NFC, permissions-converter and enabled request-logging paths. Reject a resolved server address containing credentials without writing records or returning those credentials; no secret may enter the bot-spec contract. |
| Input fidelity and security profiles | Preserve decoded submitted strings exactly, including decomposed Unicode and escaped JSON; test normalization filter behavior and DB round-trip. Verify real CSRF/authentication order and both role and permissions profiles rather than relying only on a mocked decoder. |
| Admin frontend consumer contract | Run T048's generated TypeScript client against the isolated running provider with shared fixtures, checking create/retrieve and validation, authorization and not-found results without response mocks; run the provider and consumer checks in CI. |

Run a representative timed exercise for SC-003 after implementation. SC-001/002/004/005 must be covered by integration/security/contract tests. Maintain one public contract-fixture set under `specs/002-create-configured-chatbot/contracts/fixtures/` and exercise it through actual admin and runtime validation, including non-OpenAPI constraints, numeric coercion, defaults and Unicode; do not read another component's private test resources. Verify generated frontend client/types, OpenAPI generation and errors, CycloneDX and Trivy with constitutional severity/risk treatment, and a committed runtime lock with frozen `uv` commands.

### Frontend/provider contract test

Implement the approved T048 as a concrete `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/FrontendContractIntegrationTest.java` harness and `admin-frontend/tests/contract/chatbot-api.spec.ts`. The harness starts the real Spring provider on a random loopback port with Flyway-managed PostgreSQL Testcontainers (`ddl-auto=validate`, schema-only migrations), commits isolated model/server/tool records, and passes their IDs and test principals to Vitest. Reuse the existing test JWT decoder and real authorization filters; extend the test decoder for an authenticated no-role principal and invalid-token rejection as needed. Do not mock responses or expose a test authentication endpoint. Start Vitest in a Node test environment against the actual generated client and shared fixtures; propagate its exit status and use bounded process timeouts and guaranteed teardown. This verifies the direct provider contract, not real Keycloak signatures or the browser/gateway CSRF flow; those require separate evidence and must not be claimed as passed from this test.

Keep provider-dependent Vitest cases in `admin-frontend/vitest.contract.config.ts` excluded from ordinary `npm run test`; the harness invokes `npm exec -- vitest run --config vitest.contract.config.ts` and is run explicitly via `mvn -Dtest=FrontendContractIntegrationTest -Dfrontend.contract=true test`. The harness is disabled unless that property is set, and the dedicated CI job must run the explicit command so exclusion cannot silently waive the gate. Install frontend dependencies and generate the provider OpenAPI and client first. Add the dedicated provider/client contract job to CI for admin-backend, admin-frontend, shared-fixture and workflow changes; it must provision Java, Node/npm and Docker and report failure if either process fails. Do not alter unrelated Python CI as part of this test task.

**Review verification (2026-12-01)**: `mvn -DskipTests compile` succeeded; `mvn -Dtest=TheEntityMapperTest test` passed two tests and compiled main/test sources. These non-clean commands do not prove runtime scanning or full migration correctness. Docker is unavailable, so PostgreSQL integration and `mvn clean verify` were not run.

## Project Structure

### Documentation (this feature)

```text
specs/002-create-configured-chatbot/
├── spec.md
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
└── contracts/admin-chatbot.md
```

### Source Code (repository root)

```text
admin-backend/
├── src/main/java/de/muenchen/oss/muchabo/          # current working-tree root
│   ├── chatbot/                                    # existing entities; planned creation/retrieval
│   ├── model/                                      # existing model entity/reference
│   ├── mcp/                                        # existing tool/assignment entities
│   ├── security/                                   # existing role expressions
│   └── configuration/                             # request, NFC and permissions log corrections
├── src/main/resources/db/migration/schema/        # existing Flyway schemas
└── src/test/java/                                  # existing unit, HTTP and PostgreSQL tests
admin-frontend/                                     # generate client/types from admin OpenAPI
muchabo-backend/                                    # minimal generated contract consumer/tests
```

**Structure Decision**: Keep authoritative DTOs, constraints and OpenAPI in the admin backend under `de.muenchen.oss.muchabo`; derive frontend types and runtime contract models from its OpenAPI. The runtime consumer enforces any additional constraints defined by the authoritative admin contract without maintaining a competing schema. Preserve and verify the user's in-progress package migration. The new admin draft endpoints do not replace the future runtime API: that API must later expose immutable published versions and support authenticated, version-specific request-time loading; its consumer migration is part of that future feature. Existing example API consumers remain compatible.

## Complexity Tracking

| Added Complexity | Why Needed | Simpler Alternative Rejected Because |
|---|---|---|
| Generated runtime contract consumer | FR-008 and Constitution II require the runtime to enforce the admin-defined contract, including non-OpenAPI rules. | Storage validation alone or independently maintained Python schemas do not demonstrate the same contract. Prefer OpenAPI-generated models and Pydantic; any non-expressible constraint must be documented at the admin source and enforced/tested on both sides. |
| Existing request and security logging corrections | When enabled, the request filter logs usernames; DEBUG paths can log inputs, authorization headers, cookies and token subjects. | Avoiding logging only in new service code leaves existing leaks in the feature path. Remove sensitive log content or mask before emission. |
