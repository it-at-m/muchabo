---

description: "Tasks for creating a configured chatbot"
---

# Tasks: Create a Configured Chatbot

**Input**: `specs/002-create-configured-chatbot/plan.md`, `spec.md`, `data-model.md`, `research.md`, `contracts/admin-chatbot.md`, and `quickstart.md`

**Tests**: Required by constitution 3.1.0. Write new behavior tests first and confirm they fail before implementing; reused tests must remain passing. PostgreSQL integration tests use Flyway, not only the default generated schema. No live bot is activated by this feature.

**Organization**: Shared security and contract foundations precede the P1 creation and rejection stories; the P2 tool story extends creation. `[P]` means tasks in the same phase can proceed concurrently after their stated prerequisites, with no shared file edits.

**Change in scope**: Explicit reference locking and its concurrent-change guarantees were removed at the user's request. Applicable backend and runtime contract tests were rerun; see `quickstart.md` for results and remaining checks.

## Phase 1: Setup

- [X] T001 Verify Java 25, Maven, Docker, Node/npm and uv prerequisites and the existing package migration; record any environment limitations without altering user changes in `specs/002-create-configured-chatbot/quickstart.md`.
- [X] T002 Run the existing Flyway schema baseline `mvn -Dtest=CoreDomainSchemaIntegrationTest test` from `admin-backend/` and record the result against `admin-backend/src/test/java/de/muenchen/oss/muchabo/CoreDomainSchemaIntegrationTest.java`; do not replace its coverage with generated-schema tests.
- [X] T003 [P] Create one public set of valid and invalid JSON contract fixtures for no tools, tool assignments, missing fields, numeric type, null, duplicate tool IDs, boundaries and Unicode in `specs/002-create-configured-chatbot/contracts/fixtures/bot-spec-cases.json`; reference it from both producer and consumer tests rather than copying it.

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Establish privacy, administrative access and the admin-owned contract before any creation endpoint is delivered.

### Tests first

- [X] T004 [P] Add enabled-request-logging and DEBUG log-capture tests with distinctive username, prompt, bearer token and cookie markers in `admin-backend/src/test/java/de/muenchen/oss/muchabo/configuration/filter/RequestPrivacyTest.java`, covering request, NFC and permissions-converter paths.
- [X] T005 [P] Add method-security and HTTP tests for anonymous, no-role, reader and writer principals, equivalent `keycloak-permissions` authorities, CSRF filter ordering, and isolation of local-only `no-security` in `admin-backend/src/test/java/de/muenchen/oss/muchabo/configuration/security/ChatbotSecurityTest.java`.
- [X] T006 [P] Add failing producer contract tests consuming `specs/002-create-configured-chatbot/contracts/fixtures/bot-spec-cases.json` for the admin-owned DTO rules and OpenAPI representation in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/BotSpecContractTest.java`.
- [X] T007 [P] Add failing consumer contract tests using the same fixtures against actual runtime validation, including non-OpenAPI rules, defaults, JSON numeric coercion and Unicode, in `muchabo-backend/test/test_bot_spec_contract.py`.

### Implementation

- [X] T008 Remove or mask username, request-body/header/cookie, token-subject and permission data before logging in `admin-backend/src/main/java/de/muenchen/oss/muchabo/configuration/filter/RequestResponseLoggingFilter.java`, `admin-backend/src/main/java/de/muenchen/oss/muchabo/configuration/filter/nfcconverter/NfcHelper.java`, and `admin-backend/src/main/java/de/muenchen/oss/muchabo/configuration/security/KeycloakPermissionsAuthoritiesConverter.java`; satisfy T004 with DEBUG and request logging enabled.
- [X] T009 Define chatbot write and read role expressions and equivalent least-privilege permission authorities in `admin-backend/src/main/java/de/muenchen/oss/muchabo/security/Authorities.java` and `stack/keycloak/migration/permissions/example_authorization.json`; writer creates, reader or writer retrieves, and neither profile grants unrelated rights.
- [X] T010 Provide the constitution-required isolated `no-security` local profile in `admin-backend/src/main/java/de/muenchen/oss/muchabo/configuration/security/SecurityConfiguration.java` and `admin-backend/src/main/resources/application-no-security.yml`, without disabling production authentication, method authorization or CSRF; verify T005's profile-isolation cases now and its endpoint cases at T033, and document isolation in `docs/guide/development-standards.md`.
- [X] T011 Define admin-owned shared request, response and resolved bot-spec DTOs with nested Bean Validation and Springdoc documentation in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotCreateRequestDTO.java`, `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotResponseDTO.java` and `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/BotSpecificationDTO.java`: chatbot has “required `name` (maximum 100 characters)”; configuration has “required `prompt`, numeric `temperature`, `version` (maximum 20 characters), generated `createdAt`”; model has “required unique `modelName`”; tool has “required `name`”, “existing server”, “optional description”; assignment has “required `isActive`” and “each configuration/tool pair is unique”. Reuse shared definitions, permit empty/whitespace text and do not invent a temperature range.
- [X] T012 Define in the authoritative DTO/OpenAPI source `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/BotSpecificationDTO.java` the resolved model ID/name, prompt, temperature, version, tool ID/name/active flag and server ID/name/address; document non-OpenAPI semantics and reject credential-bearing addresses without disclosing secrets. Include omitted-tools/active defaults and explicit-null rejection from `specs/002-create-configured-chatbot/contracts/admin-chatbot.md`.
- [X] T013 [P] Add mapper tests in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotMapperTest.java` for nested fields, null/default behavior and preservation of generated IDs/timestamps; verify MapStruct generates the implementation rather than using manual mapping.
- [X] T014 Create generated MapStruct mappings in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotMapper.java` for supported DTO/domain mappings, explicitly ignoring generated IDs/timestamps and unresolved associations; keep validation, lookup and relationship management out of the mapper.

**Checkpoint**: T004–T014 establish protected, privacy-safe access and the admin-owned DTO source. Generated OpenAPI and the actual runtime consumer are completed with US1; no story is releasable without them.

## Phase 3: User Story 1 - Create a chatbot with its initial configuration (Priority: P1) 🎯 MVP

**Goal**: Create one chatbot and its initial configuration atomically, return its details and retrieve it by ID, including the no-tools case.

**Independent Test**: With an existing model and writer access, create without tools, then retrieve as a reader; verify IDs, requested values, model, timestamp and committed records. Inject a save failure and verify no partial records.

### Tests first

- [X] T015 [P] [US1] Add Flyway/PostgreSQL HTTP integration tests for creation, distinct IDs, no tools, 201 response, reader retrieval, timestamp, duplicate chatbot names and repeated version labels in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotCreationIntegrationTest.java` (Story 1.1–1.3; FR-001–006, FR-012, SC-001).
- [X] T016 [P] [US1] Add a transaction failure/flush test asserting no chatbot, configuration or assignments remain and the response is safe in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotRollbackIntegrationTest.java` (Story 1.4; FR-003, FR-011, SC-002).
- [X] T017 [P] [US1] Add tests for exact decoded values with literal decomposed Unicode versus escaped JSON and boundary lengths in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotUnicodeIntegrationTest.java` (Story 1.1–1.2 and length/input edge cases).

### Implementation

- [X] T018 [P] [US1] Add `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotRepository.java` for chatbot persistence and identifier lookup; preserve the existing rule `duplicate names are permitted`.
- [X] T019 [P] [US1] Add `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigRepository.java` for configuration persistence and retrieval by chatbot ID; preserve `Version labels are neither unique nor evidence of publication or activation` and return all configurations without invented ordering.
- [X] T020 [P] [US1] Add `admin-backend/src/main/java/de/muenchen/oss/muchabo/model/ModelRepository.java` for standard existing-model lookup; preserve `Existing reference; not created or modified here`.
- [X] T021 [US1] Implement authorized transactional creation, local validation of the resolved authoritative DTO, rollback on failure, generated IDs/timestamp and read-only retrieval in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotService.java`; map inside transactions because open-in-view is disabled and never publish or activate a version.
- [X] T022 [US1] Implement `POST /chatbots` and `GET /chatbots/{chatbotId}` with method-authorized service calls, OpenAPI documentation and response DTOs in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotController.java`; create returns 201 and retrieval includes all configurations.
- [X] T023 [US1] Preserve exact decoded chatbot request strings for literal and escaped JSON without weakening authentication/header handling in `admin-backend/src/main/java/de/muenchen/oss/muchabo/configuration/filter/nfcconverter/NfcRequestFilter.java` and `admin-backend/src/main/java/de/muenchen/oss/muchabo/configuration/filter/nfcconverter/NfcRequest.java`; satisfy T017 while retaining normalization outside the affected path.
- [X] T024 [US1] Generate the authoritative OpenAPI from the running admin service into `admin-backend/api-spec/admin-backend.yaml`, confirm shared DTO constraints and error responses are exposed, and generate the existing TypeScript client/types using `admin-frontend/openapitools.json`; preserve existing example API compatibility.
- [X] T025 [US1] Configure generation of runtime contract models from `admin-backend/api-spec/admin-backend.yaml` using the existing pinned OpenAPI Generator where supported in `admin-frontend/openapitools.json` and `muchabo-backend/pyproject.toml`; add the resolved `muchabo-backend/uv.lock` for version control, justify any new dependency and avoid a competing hand-maintained schema.
- [X] T026 [US1] Implement the minimal generated-contract consumer and Pydantic boundary validation in `muchabo-backend/muchabo/bot_spec_contract.py`, enforcing admin-defined non-OpenAPI constraints as well as generated model rules; use the authoritative fixtures in T007 and do not add execution, publication, runtime loading or a remote validator.
- [X] T027 [US1] Run T006, T007, T013 and T015–T017 plus the existing `admin-backend/src/test/java/de/muenchen/oss/muchabo/CoreDomainSchemaIntegrationTest.java`; use `uv sync --frozen` and `uv run --frozen pytest` in `muchabo-backend/` and confirm actual admin/runtime valid and invalid outcomes, not just generated-artifact equality.

**Checkpoint**: US1 is independently demonstrable after T027. It is not releasable until US3 security/validation tests and all applicable quality gates pass.

## Phase 4: User Story 3 - Reject invalid or unauthorized creation (Priority: P1)

**Goal**: Reject invalid, unauthorized, unavailable-validation and missing-record requests with safe responses and no partial data.

**Independent Test**: Against the US1 API and existing model fixtures, submit missing, oversized, malformed, unauthorized and unknown-ID cases; check status, safe explanations and committed state.

### Tests first

- [X] T028 [P] [US3] Add Flyway/PostgreSQL validation tests for missing required fields, 100/101-character names, 20/21-character versions, nonnumeric/coerced temperature, permitted empty/whitespace values, nonexistent model and local validation failure in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotValidationIntegrationTest.java` (Story 3.1; FR-007–008, SC-002/004).
- [X] T029 [P] [US3] Add real-filter HTTP tests for anonymous/no-role/reader/writer create and read, both configured authority profiles, CSRF handling and unknown chatbot ID in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotAuthorizationIntegrationTest.java` (Story 3.2–3.4; FR-010–011).
- [X] T030 [P] [US3] Add tests for safe field/reference errors, local validator failure, commit-time save failure and DEBUG log capture without rejected values, prompts, tokens, cookies, personal data or internal diagnostics in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotFailureIntegrationTest.java` (FR-008, FR-011, SC-004).

### Implementation

- [X] T031 [US3] Enforce required/nested DTO constraints, strict JSON number and explicit-null handling, matching runtime rules and field-specific safe validation errors in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotCreateRequestDTO.java` and `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotController.java`; use the admin DTO/OpenAPI as the single contract source.
- [X] T032 [US3] Implement safe not-found, authorization, malformed-input, validation-infrastructure and commit-failure responses using Spring facilities in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotService.java` and `admin-backend/src/main/java/de/muenchen/oss/muchabo/common/ChatbotExceptionHandler.java`; do not echo rejected values or swallow transactional exceptions.
- [X] T033 [US3] Regenerate `admin-backend/api-spec/admin-backend.yaml` and its frontend/runtime consumers if T031–T032 change the contract, then run T006–T007, T028–T030 and `admin-backend/src/test/java/de/muenchen/oss/muchabo/configuration/security/ChatbotSecurityTest.java` under both supported security profiles with real method-security proxies and CSRF enabled; keep the isolated no-security profile out of authorization evidence.

**Checkpoint**: US1 and US3 satisfy the primary P1 creation and safety flows independently of tool assignments.

## Phase 5: User Story 2 - Configure available tools (Priority: P2)

**Goal**: Associate zero or more existing tools with a configuration, preserving per-assignment active states without modifying tools or models.

**Independent Test**: Create with two existing tools, omit one active flag and set the other false; retrieve both states and verify existing tool/model records are unchanged. Duplicate and missing references must roll back.

### Tests first

- [X] T034 [P] [US2] Add Flyway/PostgreSQL tests for two tools, default active, explicit false, null rejection, empty tools and unchanged model/tool records in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotToolsIntegrationTest.java` (Story 2.1–2.2; FR-009, SC-005).
- [X] T035 [P] [US2] Add missing/duplicate tool, missing server, credential-bearing address and atomic rollback tests in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotToolValidationIntegrationTest.java` (Story 2.3; FR-003/007/011).
- ~~T036 [US2] Coordinated locking and concurrent-reference tests.~~ Superseded: no explicit locking or concurrent-reference ordering guarantee is required.

### Implementation

- [X] T037 [P] [US2] Use standard existing-tool lookup in `admin-backend/src/main/java/de/muenchen/oss/muchabo/mcp/McpToolRepository.java`; no explicit locks or extra server repository are required. Rerun the applicable tests.
- [X] T038 [US2] Extend `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotService.java` to reject missing/repeated tools, resolve existing references, validate the resolved contract, and persist assignments in the same transaction; honor “Exactly one configuration and tool; each configuration/tool pair is unique” and “Omitted active state defaults to `true`; explicit `false` is retained”, setting both association back-references. Rerun the applicable tests after simplification.
- [X] T039 [US2] Extend `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotMapper.java` and `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotController.java` to return tool ID/name, server ID/name/address and active state using generated mappings; reject credential-bearing addresses without leaking them.
- [ ] T040 [US2] Refresh `admin-backend/api-spec/admin-backend.yaml`, generated types from `admin-frontend/openapitools.json` and runtime contract models used by `muchabo-backend/muchabo/bot_spec_contract.py`; rerun T006/T007 and T034–T035 after the lookup simplification.

**Checkpoint**: All three stories pass separately using existing test fixtures; tool assignment is not tool execution or publication.

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T041 [P] Document the admin-owned OpenAPI contract, examples, field rules, error/status behavior, Pydantic AI mapping limitations, version labels versus future immutable publication, consumer compatibility and local setup in `docs/guide/development-standards.md` and `specs/002-create-configured-chatbot/contracts/admin-chatbot.md`.
- [ ] T042 [P] Verify package/component/entity/repository scanning after the existing migration and correct the stale logging namespace in `admin-backend/src/main/resources/application-local.yml`; do not revert user changes.
- [ ] T043 Run `mvn clean verify` in `admin-backend/` for tests, Spotless, PMD, SpotBugs and findsecbugs, plus `npm ci`, `npm run lint` and `npm run test` in `admin-frontend/`; verify Springdoc generation produces `admin-backend/api-spec/admin-backend.yaml`.
- [ ] T044 Run the applicable configured ESLint, Prettier, `vue-tsc` and Vitest checks in `muchabo-frontend/package.json`; report any missing required ESLint configuration as a gate failure rather than claiming it passed.
- [ ] T045 Run frozen runtime tests and configured lint/type checks using `muchabo-backend/pyproject.toml` and `muchabo-backend/uv.lock`, then verify CycloneDX and Trivy in `.github/workflows/trivy.yml`; document applicable findings, owners, review dates and severity-based risk treatment.
- [ ] T046 Conduct the SC-003 representative five-minute first-attempt exercise with pre-existing model/tool references and record anonymous participant count, completion rate and timings in `specs/002-create-configured-chatbot/acceptance-results.md`.
- [ ] T047 Review `specs/002-create-configured-chatbot/quickstart.md`, scenario/edge-case mappings and OpenAPI examples, recording checks completed so far; record the dedicated frontend/provider results after T051. Do not claim activation or evaluation completion. A later activation must use immutable published versions and pass the bot evaluation suite.
- [ ] T048 Add the approved consumer contract tests in `admin-frontend/tests/contract/chatbot-api.spec.ts` using the actual generated TypeScript client, authenticated test principals and `specs/002-create-configured-chatbot/contracts/fixtures/bot-spec-cases.json`; cover create/retrieve success and validation, authorization and not-found responses. Write the tests before the T049–T050 harness; do not mock API responses or duplicate contract fixtures.
- [ ] T049 Implement `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/FrontendContractIntegrationTest.java`, enabled only by `frontend.contract=true`, to start the real provider on a random loopback port with Flyway PostgreSQL Testcontainers (`ddl-auto=validate`, schema-only migrations), commit isolated model/server/tool fixtures, pass IDs and test principals to Vitest, invoke `npm exec -- vitest run --config vitest.contract.config.ts` with a bounded timeout, propagate failure and always tear down. Reuse and, if necessary, extend `admin-backend/src/test/java/de/muenchen/oss/muchabo/TestSecurityConfiguration.java` for no-role/invalid-token cases; do not expose a test-auth endpoint or claim this mock decoder verifies Keycloak signatures or gateway CSRF.
- [ ] T050 Configure the dedicated Node-environment suite in `admin-frontend/vitest.contract.config.ts` and exclude it from ordinary unit tests in `admin-frontend/vitest.config.ts`; add a required job in `.github/workflows/build.yml` for backend, frontend, shared-fixture and workflow changes that provisions Java, Node/npm and Docker, generates OpenAPI/client, and explicitly runs `mvn -Dtest=FrontendContractIntegrationTest -Dfrontend.contract=true test`. Fail if provider/client execution is absent or fails; do not change unrelated Python CI.
- [ ] T051 Run `mvn -Dtest=FrontendContractIntegrationTest -Dfrontend.contract=true test` from `admin-backend/` after `npm ci` and client generation in `admin-frontend/`, then rerun frontend lint and unit tests; record the actual provider/consumer results and any separate JWT/gateway-security evidence in `specs/002-create-configured-chatbot/quickstart.md`, marking those security checks unverified if evidence is unavailable.

## Acceptance and Edge-Case Test Mapping

| Specification coverage | Tests and execution tasks |
|---|---|
| US1 scenarios 1–3; SC-001; FR-001/002/004/005/006 | T015, T017; execute T027 and T043. |
| US1 scenario 4; FR-003; SC-002 | T016; execute T027 and T043. |
| US2 scenarios 1–2; default/false/unchanged references; FR-009; SC-005 | T034 and shared contract tests T006–T007; execute T040 and T043–T045. |
| US2 scenario 3; missing/repeated tools; rollback | T035; execute T040 and T043. |
| US3 scenarios 1–4; FR-007/008/010/011; SC-004 | T028–T030, T005; execute T033 and T043. |
| Name/version length, missing values, whitespace and temperature | T017, T028, T006–T007; execute T027, T033 and T043–T045. |
| Duplicate chatbot names/version labels; no active version | T015; execute T027 and T043. |
| Missing model/tool, repeated tool and already-deleted server | T035; execute T040 and T043. Concurrent reference ordering is not guaranteed. |
| Active default/explicit false; existing tools/models unmodified | T034; execute T040 and T043. |
| Local validation unavailable; no partial records | T030 and T016; execute T027, T033 and T043. |
| Failure responses/logs exclude sensitive data and internal details | T004, T030, T035; execute T033, T040 and T043. |
| Admin API contract on provider and generated frontend consumer | T006, T015, T029 and T048; T049–T050 provide the real-provider harness and CI job; execute T033, T043 and T051. |
| SC-003 representative completion target | T046; report measured first-attempt rate and elapsed times. |

## Dependencies & Execution Order

1. **Setup → Foundation**: T001–T003 precede T004–T014. T004–T007 and T013 are written first; T008–T012 and T014 implement the foundations. Endpoint and consumer tests from T005–T007 remain pending until their implementations exist; they are not waived.
2. **Foundation → US1**: T015–T017 precede US1 implementation. T018–T020 can run concurrently; T021 depends on them and T014, T022 depends on T021, T024 depends on T022, and T025–T026 depend on generated OpenAPI. T027 is the cross-side checkpoint.
3. **US1 → US3 and US2**: Both exercise the creation endpoint. US3 is P1 and must pass before release; US2 is P2 and extends the same DTO/service/controller files. Do not edit shared files for the two stories simultaneously; their tests can be prepared independently after US1.
4. **Polish**: T041–T042 can run independently after their inputs stabilize. T043–T047 run after all selected story work and contract regeneration. Write T048 first; T049 provides the provider harness and T050 the dedicated suite/CI job. Run T051 only after T048–T050 and client generation. Security and constitutional quality checks cannot be skipped for an MVP release.

## Parallel Examples

- **US1**: T015, T016 and T017 write different test files; after tests are prepared, T018, T019 and T020 create independent repositories.
- **US3**: T028, T029 and T030 write distinct validation, authorization and error test files before T031–T032 modify shared implementation.
- **US2**: T034 and T035 cover tool assignment and rejection; T037 can proceed while avoiding concurrent edits to the service or controller.

## Implementation Strategy

1. Complete setup and foundational privacy, security, DTO and contract test work.
2. Deliver US1 with local admin validation, generated frontend/runtime consumers and cross-side contract tests; demonstrate creation/retrieval without tools.
3. Complete US3's P1 validation/security checks before any release, then add US2 tool assignments and reference-validation tests.
4. Run all applicable quality gates and the timed acceptance exercise. Publication, runtime execution and bot activation remain outside this feature; any later activation requires immutable published versions and successful evaluations.
