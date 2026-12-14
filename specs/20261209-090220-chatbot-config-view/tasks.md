---

description: "Implementation tasks for chatbot configuration management"
---

# Tasks: Chatbot Configuration View

**Input**: `specs/20261209-090220-chatbot-config-view/plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/admin-chatbot-configuration.md`, and `quickstart.md`.

**Tests**: Automated behavior tests are mandatory under the constitution. Write each new test before its implementation and verify it fails for the missing behavior; existing tests must continue to pass. Testcontainers tests require a Podman-backed Docker-compatible service and must use the Flyway-managed PostgreSQL schema when testing migrations and concurrency.

**Organization**: Stories follow specification order and retain independent fixture-based tests. The full admin-created and selected configuration flow requires US2 and US3 in addition to US1.

## Format: `[ID] [P?] [Story] Description`

- **[P]** means the task has no dependency on another incomplete task in its parallel group and changes different files.
- **[US1]–[US4]** identify the specification's user stories. Paths are repository-relative.

## Phase 1: Setup (Shared Infrastructure)

**Purpose**: Confirm the existing project and test infrastructure without introducing new dependencies.

- [X] T001 Review `admin-backend/README.md`, `admin-backend/pom.xml`, and `specs/20261209-090220-chatbot-config-view/quickstart.md`; configure Java 25, Maven and a Podman-compatible Testcontainers connection and identify disposable PostgreSQL and JWT fixtures.
- [X] T002 Run `mvn test` from `admin-backend/` to establish baseline coverage, including existing `admin-backend/src/test/java/de/muenchen/oss/muchabo/CoreDomainSchemaIntegrationTest.java` and `admin-backend/src/test/java/de/muenchen/oss/muchabo/theentity/TheEntityIntegrationTest.java`; record any pre-existing failures before adding tests.

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: Provide durable selection, shared authorization, retrieval and error infrastructure used by all stories.

### Tests first

- [X] T003 Add PostgreSQL/Flyway upgrade tests in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigMigrationTest.java`: seed a V003 database, migrate, verify existing configurations become inactive, reject two active rows for one chatbot, permit one active row for each of two chatbots, and validate the schema. Use Flyway rather than Hibernate `create-drop`.

### Implementation

- [X] T004 Add `admin-backend/src/main/resources/db/migration/schema/V004__Chatbot_Config_Active.sql` with `chatbot_config.is_active BOOLEAN NOT NULL DEFAULT FALSE` and a PostgreSQL partial unique index on active `chatbot_id`; retain existing records and V001–V003 migrations.
- [X] T005 Update `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfig.java` to map the active flag without changing existing identity, timestamp, references or tool mappings. Preserve the data-model constraints verbatim: "Exactly one existing chatbot and model; zero or more tool assignments. All listed fields are required; empty prompt/version and duplicate labels are permitted. Timestamp and identity survive edits." The version is "at most 20 characters"; no additional temperature range or nonempty-text rule is allowed.
- [X] T006 [P] Add `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotRepository.java` and `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigRepository.java` with owner-scoped lookups, active lookup, deterministic full listing and a pessimistic write lock on the chatbot row; do not infer selection from version or timestamp.
- [X] T007 [P] Add read/write authority constants in `admin-backend/src/main/java/de/muenchen/oss/muchabo/security/Authorities.java`: reads use reader or writer, writes use writer; preserve the existing example authorities.
- [X] T008 Add safe structured application-error handling in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigExceptionHandler.java` for the status/code pairs in `specs/20261209-090220-chatbot-config-view/contracts/admin-chatbot-configuration.md`; never expose prompt contents, credentials, stack traces or database details, and leave 401/403 to the existing security filter.
- [X] T009 Run `mvn -Dtest=ChatbotConfigMigrationTest test` from `admin-backend/` and verify `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigMigrationTest.java` passes with the migrated PostgreSQL schema before starting story implementation.

**Checkpoint**: Schema, locking entry point, role expressions and safe error infrastructure are available. Story tests may use existing entities and direct database fixtures; they must not depend on other stories' endpoints.

## Phase 3: User Story 1 - Retrieve the active configuration (Priority: P1) 🎯 MVP

**Goal**: Return the selected configuration and its tool assignments to authorized consumers.

**Independent Test**: Seed two configurations and tool assignments directly in a disposable database, mark one active, and verify the active lookup as reader/writer plus distinct missing, denied and failure results. No create or activation endpoint is needed for this test.

### Tests first

- [X] T010 [P] [US1] Add `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ActiveConfigurationContractTest.java` to cover US1 scenarios 1–3: active JSON fields including active/inactive tool assignments, unknown chatbot vs no active selection, reader/writer success, anonymous 401 and unauthorized 403 without content leakage.
- [X] T011 [P] [US1] Add `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ActiveConfigurationIntegrationTest.java` for US1 scenarios 1, 2 and 4: two independently seeded configurations, empty tools, missing selection with zero or multiple configurations, injected retrieval failure, non-finite stored temperature and consistent model/tool data under concurrent changes; assert safe 500 rather than partial or invalid JSON.

### Implementation

- [X] T012 [US1] Create detail and tool-assignment response records in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotConfigResponseDTO.java` and `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotToolResponseDTO.java` matching `specs/20261209-090220-chatbot-config-view/contracts/admin-chatbot-configuration.md`, including `model.modelName`, timestamp, active flags and an empty tools array when appropriate.
- [X] T013 [US1] Implement authorized active lookup and consistent-snapshot DTO mapping inside a read transaction in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigService.java`; distinguish unknown chatbot, no active configuration and retrieval failure, and reject non-finite stored temperature as a safe retrieval failure.
- [X] T014 [US1] Add `GET /chatbots/{chatbotId}/configuration` with bearer security, Javadoc and explicit OpenAPI success/error metadata in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigController.java`; enforce authorization before protected lookups and request validation, including malformed UUIDs.
- [X] T015 [US1] Run `mvn -Dtest=ActiveConfigurationContractTest,ActiveConfigurationIntegrationTest test` from `admin-backend/` and verify `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ActiveConfigurationContractTest.java` and `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ActiveConfigurationIntegrationTest.java` pass.

**Checkpoint**: US1 works independently with pre-provisioned active configurations; administrative creation and activation remain later increments.

## Phase 4: User Story 2 - Create, inspect and update configurations (Priority: P1)

**Goal**: Create inactive configurations, list and inspect versions, and edit existing records.

**Independent Test**: Seed a chatbot and model, create two configurations with duplicate version labels, list and inspect both, update one and verify persistence, identity and creation time.

### Tests first

- [X] T016 [P] [US2] Add `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigManagementContractTest.java` for US2 scenarios 1–6 and configuration-write denial in scenario 7: create/list/detail/update JSON and status codes, stable ordering, empty list vs unknown chatbot, malformed UUID/JSON, rejected unknown fields, null/missing input, nonexistent references and denied writes with no state change. Assignment-write denial is covered separately by T028.
- [X] T017 [P] [US2] Add `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigManagementIntegrationTest.java` for US2 scenarios 1–6: duplicate labels, empty and whitespace strings, version lengths 20 and 21, finite temperatures outside conventional ranges, nonexistent chatbot/model, active and inactive edits, empty tools and unchanged ID/creation time; verify failure rollback against PostgreSQL.

### Implementation

- [X] T018 [P] [US2] Add full-replacement request and summary records in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotConfigRequestDTO.java` and `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotConfigSummaryDTO.java`; enforce the contract's constraints "All four properties are required and non-null", "Prompt and version may be empty or whitespace; version is at most 20 characters", and "temperature is a finite JSON number representable as a Java Double; no additional range is imposed"; reject unknown properties.
- [X] T019 [P] [US2] Add `admin-backend/src/main/java/de/muenchen/oss/muchabo/model/ModelRepository.java` for lookup of existing models without adding catalogue management.
- [X] T020 [US2] Extend `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigService.java` with authorized create/list/detail/update; create inactive with empty assignments, preserve ID/creation time and activation on edit, and lock the owning chatbot for edits to prevent stale active-flag writes.
- [X] T021 [US2] Extend `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigController.java` with the list, detail, create and full-replacement update endpoints and documented responses from `specs/20261209-090220-chatbot-config-view/contracts/admin-chatbot-configuration.md`; enforce authorization before UUID conversion or body validation so unauthorized malformed requests return 401/403 rather than 400.
- [X] T022 [US2] Run `mvn -Dtest=ChatbotConfigManagementContractTest,ChatbotConfigManagementIntegrationTest test` from `admin-backend/` and verify `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigManagementContractTest.java` and `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigManagementIntegrationTest.java` pass; assignment-write denial is tested by T028 and executed by T034 after US4 exists.

**Checkpoint**: Configuration creation, list, inspection and editing work with seeded model/chatbot records independently of activation endpoints.

## Phase 5: User Story 3 - Select and manage versions (Priority: P1)

**Goal**: Atomically select one active configuration and delete inactive configurations safely.

**Independent Test**: Seed two configurations and assignments, select them in turn, inspect active and inactive outcomes, delete the inactive record, and race simultaneous activations.

### Tests first

- [X] T023 [P] [US3] Add `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigActivationContractTest.java` for US3 scenarios 1–4: switching/reselection, retained previous configuration, active-delete 409 with actionable guidance, inactive-delete 204 and cascades, unknown/cross-chatbot targets, and unauthorized writes.
- [X] T024 [P] [US3] Add `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigConcurrencyIntegrationTest.java` for US3 scenario 5 and failure edge cases: synchronized independent committed PostgreSQL transactions race activation/activation and activation/deletion, and verify rollback after injected failure using seeded fixtures. Add a separate activation/edit race using the actual US2 edit service from T020; assert at most one active row, consistent active lookup and preserved data. The test file may be written before T020, but the edit-race execution requires T020.

### Implementation

- [X] T025 [US3] Extend `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigService.java` with write-authorized activation and inactive deletion: acquire the shared chatbot lock before validation/mutation, verify ownership, deactivate and flush before activating, treat repeated activation as a no-op, block active deletion and roll back failures.
- [X] T026 [US3] Extend `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigController.java` with `PUT /chatbots/{chatbotId}/configurations/{configId}/activation` and `DELETE /chatbots/{chatbotId}/configurations/{configId}` and the documented 200/204/404/409 outcomes.
- [X] T027 [US3] After T020, run `mvn -Dtest=ChatbotConfigActivationContractTest,ChatbotConfigConcurrencyIntegrationTest test` from `admin-backend/` against Flyway-managed PostgreSQL; verify `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigConcurrencyIntegrationTest.java` uses separate transactions and synchronization barriers rather than a single test transaction. The activation/activation, activation/deletion and rollback tests can be run independently with seeded fixtures before T020 by selecting those test methods.

**Checkpoint**: Selection and deletion are independently testable with fixtures. With US1 and US2, administrators can create, activate and retrieve configurations through the API.

## Phase 6: User Story 4 - Manage configuration tools (Priority: P2)

**Goal**: Assign existing tools, change assignment status and remove assignments without altering catalogue records.

**Independent Test**: Seed a configuration and two tools, create an assignment, deactivate it, inspect it, reject a duplicate and remove it while verifying the other configuration/tool records remain unchanged.

### Tests first

- [X] T028 [P] [US4] Add `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotToolAssignmentContractTest.java` for US4 scenarios 1–5 and US2 scenario 7: assignment JSON/default, update, remove, duplicate-active and duplicate-inactive conflicts, missing/misowned configuration/tool/assignment, invalid/unknown fields, and anonymous/reader write denial with unchanged data.
- [X] T029 [P] [US4] Add `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotToolAssignmentIntegrationTest.java` for isolation across configurations, no-tools views, inactive assignment visibility, retained tool/server records, concurrent duplicate assignments, and assignment-write versus configuration-delete rollback using Flyway-managed PostgreSQL.

### Implementation

- [X] T030 [P] [US4] Add assignment request records in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotToolCreateRequestDTO.java` and `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotToolUpdateRequestDTO.java`; preserve the constraints "Exactly one configuration and tool; pair is unique even when inactive; active by default" and require a present non-null tool UUID or boolean respectively, rejecting unknown properties.
- [X] T031 [P] [US4] Add `admin-backend/src/main/java/de/muenchen/oss/muchabo/mcp/McpToolRepository.java` and `admin-backend/src/main/java/de/muenchen/oss/muchabo/mcp/ChatbotToolRepository.java` for existing-tool and parent-scoped assignment lookup; retain existing database uniqueness and cascade constraints.
- [X] T032 [US4] Extend `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigService.java` with writer-authorized assign/update/remove operations under the same chatbot lock as deletion; map duplicate-pair races to `TOOL_ALREADY_ASSIGNED` and preserve all unrelated assignments, tools and servers.
- [X] T033 [US4] Extend `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigController.java` with the three `/chatbots/{chatbotId}/configurations/{configId}/tools` operations and documented 201/200/204/404/409 responses.
- [X] T034 [US4] Run `mvn -Dtest=ChatbotToolAssignmentContractTest,ChatbotToolAssignmentIntegrationTest test` from `admin-backend/` and verify `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotToolAssignmentContractTest.java` and `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotToolAssignmentIntegrationTest.java` pass.

**Checkpoint**: Tool assignment management works with independently seeded configuration and catalogue records; it does not execute tools or manage catalogues.

## Final Phase: Polish & Cross-Cutting Concerns

**Purpose**: Validate the complete feature, its security boundary and its documented interface.

- [X] T035 Add real-filter tests in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigSecurityIntegrationTest.java` for anonymous, reader and writer requests, authorization before record disclosure, CSRF behavior on every write family and safe errors. For malformed UUIDs and JSON, assert missing/invalid credentials return 401 and authenticated callers without the required role return 403 before validation, while authorized writers receive 400 and no data changes; supply valid CSRF credentials when required so CSRF rejection does not mask the role check. Update `admin-backend/src/main/java/de/muenchen/oss/muchabo/configuration/security/SecurityConfiguration.java` as needed to enforce authorization before request binding, and document any narrowly scoped CSRF change.
- [ ] T036 Run the complete controlled acceptance exercise in `specs/20261209-090220-chatbot-config-view/quickstart.md`: 10 active lookups, all specified failure outcomes, duplicate versions, two independent administrator workflows, tool operations and unchanged state after invalid/unauthorized writes; record results in `specs/20261209-090220-chatbot-config-view/quickstart.md` without credentials.
- [X] T037 Regenerate and review `admin-backend/api-spec/admin-backend.yaml` from the running local backend using `mvn springdoc-openapi:generate` per `admin-backend/README.md`; confirm endpoint shapes, bearer security and documented success/error responses match `specs/20261209-090220-chatbot-config-view/contracts/admin-chatbot-configuration.md` without hand-editing generated YAML.
- [X] T038 Update `admin-backend/README.md` with configuration endpoint access, actual CSRF handling, required service identity and migration behavior; document runtime-client coordination as follow-up without editing `muchabo-backend/` or generated clients.
- [X] T039 Run `mvn spotless:check` and `mvn clean verify` from `admin-backend/`, covering established tests, new behavior tests, PMD, SpotBugs and Find Security Bugs; check links and formatting in `specs/20261209-090220-chatbot-config-view/` and review changes against FR-013 and the constitution.

**Bot evaluation**: Not applicable: no model execution, tool execution or conversation behavior is introduced. No frontend accessibility test is needed because no user interface is changed.

## Dependencies & Execution Order

### Phase Dependencies

- Phase 1 → Phase 2 → story phases. T003 precedes T004–T005 and T009 verifies the migrated foundation.
- US1 can be completed from database fixtures after Phase 2. US2 can be fixture-tested without US3 or US4; US3 and US4 can also use database fixtures, but their implementation extends US1's shared service/controller. US3 and US4 must be integrated after T013–T014 and coordinated with US2's edits to those same files. T024's activation/edit race uses T020's actual edit service; T027's full test run therefore requires T020, while the remaining US3 tests can run independently with fixtures.
- Complete T018–T019 before T020, T020 before T021, T030–T031 before T032, and T032 before T033. T025 must not run concurrently with T020 or T032 because all modify the same service. The corresponding controller tasks T014, T021, T026 and T033 must also be serialized.
- Final-phase tasks follow the applicable story implementations; T035 must precede final verification T039. T037 requires a running backend and T036 requires all stories and appropriate provisioned fixtures.
- A complete API-based MVP journey requires US1 + US2 + US3. US1 alone is a read-only MVP for already provisioned active configurations.

### Scenario and Edge-Case Coverage

| Specification coverage | Test tasks and execution |
|------------------------|--------------------------|
| US1 scenarios 1–4; empty/no-active chatbot, protected data, read failures and non-finite stored values | T010–T011, executed by T015. |
| US2 scenarios 1–6; US2 scenario 7 configuration writes; empty/whitespace values, duplicate labels, invalid model, active/inactive edits and rollback | T016–T017, executed by T022. US2 scenario 7 assignment writes is covered by T028, executed by T034. |
| US3 scenarios 1–5; unknown or cross-chatbot activation, active deletion, atomic selection, rollback and concurrent activation/edit/deletion | T023–T024, executed by T027. Direct uniqueness and existing-data upgrade are covered by T003, executed by T009. |
| US4 scenarios 1–5; no tools, inactive duplicates, unrelated records, unknown/misowned references and concurrent writes | T028–T029, executed by T034. |
| Cross-cutting JWT/role/CSRF, no disclosure, scope and contract/OpenAPI | T010, T016, T023, T028 and T035, executed by T015/T022/T027/T034 and the full suite in T039; T037–T039 verify contract, interface coordination and scope. |
| Existing schema and example-management regression coverage | T002 and T039 execute `admin-backend/src/test/java/de/muenchen/oss/muchabo/CoreDomainSchemaIntegrationTest.java` and `admin-backend/src/test/java/de/muenchen/oss/muchabo/theentity/TheEntityIntegrationTest.java`. |

## Parallel Opportunities

- **Foundation**: After T005, T006 and T007 can run in parallel; both finish before story implementation needs repositories and authorization.
- **US1**: T010 and T011 create different test files and can be written in parallel before T012–T014.
- **US2**: T016 and T017 can be written in parallel; after the test-first checkpoint, T018 and T019 can be implemented in parallel.
- **US3**: T023 and T024 can be written in parallel before T025–T026; executing T024's activation/edit race additionally requires T020.
- **US4**: T028 and T029 can be written in parallel; after the test-first checkpoint, T030 and T031 can run in parallel before T032.
- Parallel story tests can use distinct files and independently seeded databases; never parallelize changes to the shared service/controller without coordination.

## Implementation Strategy

### MVP First

1. Complete setup and the foundational migration, repositories, authorization and error handling.
2. Deliver US1 with a pre-provisioned active configuration; run its independent tests and validate the read-only consumer contract.
3. Add US2 and US3 for the first complete administrator-to-consumer workflow; then add US4 for tools.

### Incremental Delivery

1. US1: retrieve a selected configuration from controlled fixtures.
2. US2: create, list, inspect and update configurations without requiring activation endpoints.
3. US3: select and delete configurations with transactional concurrency protection.
4. US4: manage configuration-specific tool assignments.
5. Finish security, OpenAPI generation, manual acceptance and full Maven verification before a pull request.

## Notes

- Preserve existing unrelated changes, use the current `de.muenchen.oss.muchabo` package tree, and do not create new frontend or runtime functionality.
- Use the component's established Java 25/Maven configuration; do not manually edit generated API or client files.

## Phase 7: Convergence

- [X] T040 CRITICAL: Add PostgreSQL-backed behavior tests that replace an active and an inactive configuration with a different existing model and changed prompt, temperature, and version; retrieve each and verify every persisted field, ID, creation time, and activation state per Constitution II and US2/AC4 (partial).
- [X] T041 CRITICAL: Add an API behavior test that updates an assignment while the same tool is assigned to another configuration and verifies that the other assignment, tool, and server remain unchanged per Constitution II and US4/AC2 (partial).
- [X] T042 CRITICAL: Add a synchronized PostgreSQL assignment-write versus configuration-delete test with an injected transactional failure; verify rollback, committed outcomes, and preservation of unrelated records per Constitution II and T029 (partial).
- [X] T043 Return safe, actionable invalid-input messages identifying the applicable field or constraint for configuration and assignment writes without exposing submitted content, and test representative errors per FR-008 and T008 (partial).
- [X] T044 Reject nonzero JSON temperatures that underflow to zero rather than being representable as Java `Double`, including positive and negative examples, while retaining finite values and the absence of an arbitrary temperature range; verify no data changes per FR-005 and T018 (partial).
- [X] T045 Reject malformed noncanonical UUIDs such as `1-1-1-1-1` in every chatbot, configuration, and assignment path after authentication and authorization; test authorized 400 and unauthorized 401/403 outcomes without data disclosure or mutation per T014 and T021 (partial).
- [X] T046 Preserve submitted prompt and version text through the JSON request pipeline, including decomposed Unicode and equivalent escaped JSON forms, without changing unrelated routes; add create/update round-trip tests per FR-004 and FR-007 (contradicts).
- [X] T047 Map active-configuration retrieval failures occurring outside the service method body, including transaction initialization or completion failures, to the documented safe retrieval error while preserving security-filter outcomes; add failure-injection tests per T008 and T013 (partial).
- [X] T048 Validate the actual upgraded V003 PostgreSQL schema against the entity mapping after Flyway migration in `ChatbotConfigMigrationTest`, rather than relying solely on Flyway migration-history validation per T003 (partial).
- [X] T049 Add automated OpenAPI contract tests covering chatbot endpoint paths, bearer security, request schemas, and success/error response metadata per plan: behavior test mapping and T037 (missing).
- [ ] T050 Complete the controlled acceptance exercise already specified by T036, including ten lookups, failure outcomes, unchanged-state checks, and two independent human administrators; record results without credentials per SC-001 through SC-005 and T036 (missing).
- [ ] T051 Coordinate the documented admin API and service identity with runtime consumer maintainers and record the notification or agreed follow-up without modifying runtime or generated clients per plan: interface coordination and T038 (partial).

## Phase 8: Convergence

- [X] T052 CRITICAL: Strengthen the PostgreSQL activation/activation, activation/deletion, and activation/edit tests so synchronization establishes overlapping independent transactions and actual contention before release; verify committed outcomes, active lookup, and preserved data per Constitution II and T024 (partial).
- [X] T053 Apply reader-or-writer authorization to HEAD requests handled by the configuration GET endpoints before UUID binding, and add real-filter tests for reader, writer, anonymous, and unauthorized callers with valid and malformed paths per FR-011 and T014 (partial).
- [ ] T054 Complete the deferred controlled acceptance exercise with two independent human administrators and record the specified lookup, failure, and unchanged-state results without credentials per T036 and T050 (missing).
- [ ] T055 Obtain and record the runtime consumer maintainer notification or agreed follow-up on API credentials and future client integration without changing runtime code per T051 and plan: interface coordination (partial).
- [X] T056 Extend the active and inactive full-replacement behavior test to assert that each retrieved detail response returns the preserved creation timestamp per T040 (partial).
