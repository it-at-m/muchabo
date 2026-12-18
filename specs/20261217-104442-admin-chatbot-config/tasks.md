---
description: "Implementation tasks for the admin chatbot configuration view"
---

# Tasks: Admin Chatbot Configuration View

**Input**: `specs/20261217-104442-admin-chatbot-config/plan.md`, `spec.md`, `research.md`, `data-model.md`, `contracts/`, and `quickstart.md`.

**Tests**: Automated behavior tests are required by the constitution. Write new behavior tests before the associated implementation and verify they fail for the intended missing behavior; existing tests must remain passing. Backend contract tests precede endpoint implementation; generated-client compatibility tests run after regeneration and must pass against that published contract before frontend integration. Paths below are repository-relative. Do not edit generated API/client files manually.

**Organization**: Tasks are grouped by story. `[P]` marks independent tasks on separate files whose prerequisites have already been completed; `[USn]` identifies the corresponding story.

## Phase 1: Setup

**Purpose**: Prepare existing module environments without creating a new project or dependency.

- [ ] T001 [P] Install frontend dependencies using `npm ci` in `admin-frontend/` with Node `>=26.13 <27` and npm `>=11.20 <12`, and generate the current client with `npm run pre-build` from `admin-frontend/openapitools.json`.
- [ ] T002 [P] Verify Java 25, Maven, and Testcontainers-compatible Podman availability for `admin-backend/pom.xml`; run the existing backend tests from `admin-backend/` with `mvn test` and record any environment blocker.

## Phase 2: Foundational Prerequisites

**Purpose**: Shared error interpretation used by all stories; backend authorization remains authoritative.

- [ ] T003 Write failing behavior tests in `admin-frontend/tests/unit/chatbotErrors.spec.ts` for generated-client response errors: 401/403, invalid input, missing chatbot/configuration/tool, active-delete and duplicate-tool conflicts, unexpected failure, and safe fallback without exposing internal messages.
- [ ] T004 Implement the tested status/code-to-localizable-error mapping in `admin-frontend/src/api/chatbotErrors.ts`, including security responses without a structured body; do not alter generated client code.

**Checkpoint**: Shared error tests pass; US1 can start. Other stories need the usable US1 view as specified in Dependencies.

## Phase 3: User Story 1 - Find a chatbot and inspect configurations (P1) 🎯 MVP

**Goal**: Select by catalogue or UUID and inspect confirmed configuration details, including explicit empty/error states.

**Independent Test**: Open one chatbot from the list and by UUID, inspect active and inactive configurations, and verify empty, missing, denied and failed loads without stale cross-chatbot data.

### Tests for User Story 1

- [ ] T005 [P] [US1] Create failing `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotCatalogueContractTest.java` tests for all chatbots including unconfigured ones, UUID/name fields, duplicate names, UUID ordering, empty result and sanitized storage failure, per `specs/20261217-104442-admin-chatbot-config/contracts/chatbot-catalogue.md`.
- [ ] T006 [P] [US1] Create failing `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotCatalogueSecurityIntegrationTest.java` real-filter and method-security tests for GET and HEAD as reader, writer, unauthenticated and wrong-role identities, with no protected output on denial.
- [ ] T007 [P] [US1] Create failing `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotCatalogueOpenApiContractTest.java` checks for GET `/chatbots`, UUID/name schema, bearer security and 200/401/403/500 responses.
- [ ] T008 [P] [US1] Create failing `admin-frontend/tests/unit/ChatbotSelection.spec.ts` behavior tests for catalogue and UUID selection of the same chatbot, invalid/unknown UUID, empty/failing catalogue with UUID entry still usable, reader navigation, keyboard operation and accessible names; add `admin-frontend/tests/unit/userinfo.spec.ts` cases selecting only the configured role client, unrelated first client, missing configuration/entry, and reader/writer roles, plus read-access and denial tests in `admin-frontend/tests/unit/ChatbotConfigurationAccess.spec.ts`.
- [ ] T009 [P] [US1] Create failing `admin-frontend/tests/unit/ChatbotConfigurationView.spec.ts` behavior tests for multiple/duplicate/empty versions, full details and inactive tools, no configurations versus no active selection, denied/failed loads, switching selection, late responses and no stale or unrelated content; add keyboard access, names and textual status tests for the read-only view in `admin-frontend/tests/unit/ChatbotConfigurationAccessibility.spec.ts`.

### Implementation for User Story 1

- [ ] T010 [P] [US1] Add a deterministic UUID-ascending catalogue query in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotRepository.java` that includes all chatbot records, including those without configurations.
- [ ] T011 [P] [US1] Add `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotSummaryDTO.java` with UUID `id` and string `name`; preserve that chatbot has "Zero or more configurations; at most one active configuration."
- [ ] T012 [US1] Implement read-only, method-authorized catalogue loading and sanitized failures in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotCatalogueService.java` using T010–T011; return `[]` only for a successful empty result.
- [ ] T013 [US1] Add reader/writer GET and HEAD `/chatbots` matchers in `admin-backend/src/main/java/de/muenchen/oss/muchabo/configuration/security/SecurityConfiguration.java` without changing existing write or CSRF security.
- [ ] T014 [US1] Expose `GET /chatbots` with DTO, bearer security and documented 200/401/403/500 responses in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotCatalogueController.java`; HEAD must return the same status/headers without a body.
- [ ] T015 [US1] After T010–T014, start or restart the local backend with the changes, then from `admin-backend/` regenerate `admin-backend/api-spec/admin-backend.yaml` using the running local backend and `mvn springdoc-openapi:generate`. Run `npm run pre-build` from `admin-frontend/` to regenerate `admin-frontend/src/api/generated/`; review rather than hand-edit either output. After generation and before T016–T020, add and pass `admin-frontend/tests/unit/ChatbotApiContract.spec.ts` checks of generated-client catalogue/configuration request paths, payloads, responses and errors against the currently implemented contracts; T005–T007 provided the earlier failing backend contract tests. The new temperature-write rule is tested and generated separately in US2.
- [ ] T016 [P] [US1] Add the reader/writer-protected file route `admin-frontend/src/routes/chatbot-configurations.vue` and a role-filtered entry in `admin-frontend/src/components/TheNavigationDrawer.vue`, following existing navigation and route metadata conventions.
- [ ] T017 [P] [US1] Implement catalogue loading and labelled canonical UUID selection in `admin-frontend/src/components/chatbot/ChatbotSelection.vue`, independently displaying loading, empty, failure and UUID-entry states.
- [ ] T018 [P] [US1] Implement confirmed configuration list/detail rendering in `admin-frontend/src/components/chatbot/ChatbotConfigurationDetails.vue`; key by UUID because "Version is not a unique key." Show version, creation time and active flag, model, prompt, temperature and tool name/server UUID/assignment state; show no-active and empty states distinctly.
- [ ] T019 [P] [US1] Add German navigation, selection, detail, state and safe-error messages to `admin-frontend/src/locales/de.json`, including textual status and instructions independent of color.
- [ ] T051 [US1] Before T020 ships, configure the admin frontend npm build step in `.github/workflows/build.yml` with an `env` entry passing the non-secret GitHub repository variable `VITE_ADMIN_ROLE_CLIENT_ID`. Require a nonempty value and coordinate it with the target backend's `refarch.security.client-id`; the published image contains build-time settings, so deployments with different client IDs need appropriately configured builds. Verify the build uses the intended value without relying on undocumented action inputs.
- [ ] T020 [US1] Connect T016–T019 through `admin-frontend/src/routes/chatbot-configurations.vue` and `admin-frontend/src/api/ApiFactory.ts`: use generated clients, independently load catalogue and configuration data, clear data on selection change/denial, and ignore obsolete responses. In `admin-frontend/src/constants.ts` and `admin-frontend/src/stores/userinfo.ts`, select roles solely from non-secret build setting `VITE_ADMIN_ROLE_CLIENT_ID`, configured to match backend `refarch.security.client-id`; return no roles if the setting or matching entry is missing, without falling back to the first entry.
- [ ] T021 [US1] Run the new catalogue, role-selection and generated-client tests and existing `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ActiveConfigurationContractTest.java` and `ChatbotConfigManagementContractTest.java`, plus T008–T009. Before declaring MVP usable, exercise a real reader session via `specs/20261217-104442-admin-chatbot-config/quickstart.md`; if forwarding is missing, configure token relay in `stack/docker-compose.yml` and retest. Report blocked authentication as an MVP blocker.

**Checkpoint**: Read-only US1 is usable with authorized identities and can be demonstrated independently.

## Phase 4: User Story 2 - Create, edit and select configurations (P1)

**Goal**: Writers create and edit configurations and deliberately activate one.

**Independent Test**: Create two configurations, edit one, activate each in turn and verify confirmed values and active status after returning to the view.

### Tests for User Story 2

- [ ] T022 [P] [US2] Create failing `admin-frontend/tests/unit/ChatbotConfigurationForm.spec.ts` and extend `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigManagementContractTest.java`, `ChatbotConfigManagementIntegrationTest.java`, `ChatbotConfigActivationContractTest.java`, `ChatbotToolAssignmentContractTest.java` and `ChatbotConfigOpenApiContractTest.java` for POST/PUT acceptance of 0 and 1.0, rejection just below/above bounds including values rounded to 0/1, non-finite and nonzero-underflow values, rollback, legacy out-of-range reads/activation/tool operations/correction, write-only OpenAPI limits, create/edit, unknown model, empty/whitespace text and Unicode limits. Update existing tests that expect out-of-range writes to succeed while preserving their unrelated behavioral assertions; add form/activation keyboard/name tests in `admin-frontend/tests/unit/ChatbotConfigurationAccessibility.spec.ts` and reader/writer controls and denied-write behavior in `admin-frontend/tests/unit/ChatbotConfigurationAccess.spec.ts` before implementation.
- [ ] T023 [P] [US2] Create failing `admin-frontend/tests/unit/ChatbotConfigurationMutation.spec.ts` tests for inactive creation with no tools, saved identity/time preservation, activation replacing the previous active state, pending duplicate submissions, failed saves/activation and failed refresh without false success.

### Implementation for User Story 2

- [ ] T024 [US2] Implement matching create/full-update validation in `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/dto/ChatbotConfigRequestDTO.java` and `admin-frontend/src/util/chatbotConfigValidation.ts`: "Version is at most 20 Unicode code points, and version and prompt may be empty or whitespace. Stored text cannot contain NUL or unpaired surrogates." Enforce finite representable temperature from 0 through 1.0 inclusive; compare original decimal bounds before conversion and reject nonzero underflow. Preserve legacy out-of-range reads, activation and tool operations. Update error guidance and write-only OpenAPI bounds without narrowing response schemas, restart the local backend, regenerate `admin-backend/api-spec/admin-backend.yaml` via `mvn springdoc-openapi:generate`, then regenerate `admin-frontend/src/api/generated/` via `npm run pre-build` before T025–T026.
- [ ] T025 [P] [US2] Implement create/edit form and separate confirmed/draft state in `admin-frontend/src/components/chatbot/ChatbotConfigurationForm.vue`; preserve whitespace and failed drafts, show existing out-of-range values without clamping, require an in-range correction to save, and display actionable errors without claiming success.
- [ ] T026 [P] [US2] Implement create, full-field update and activation using generated clients in `admin-frontend/src/composables/useChatbotConfigurationMutations.ts`: each configuration "Belongs to one chatbot and references one existing model."; "Editing replaces those four fields while preserving identity, creation time, active status and assignments."; and "Activating a configuration replaces the active selection for that chatbot atomically; other configurations remain." Refresh confirmed summaries/details and reject obsolete responses.
- [ ] T027 [US2] Add German labels and feedback for create, edit, validation, activation, pending and failed refresh states in `admin-frontend/src/locales/de.json`.
- [ ] T028 [US2] Integrate writer-only form and activation actions into `admin-frontend/src/routes/chatbot-configurations.vue` using `useHasAnyRole`, T025–T027 and the existing selected chatbot/configuration state.
- [ ] T029 [US2] Run T022–T023 plus existing `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigManagementContractTest.java`, `ChatbotConfigManagementIntegrationTest.java`, `ChatbotConfigActivationContractTest.java`, `ChatbotToolAssignmentContractTest.java`, `ChatbotConfigOpenApiContractTest.java` and `ChatbotConfigConcurrencyIntegrationTest.java`; re-run T015 generated-client compatibility checks against `specs/20261217-104442-admin-chatbot-config/contracts/configuration-write.md`, verify US2 and record that accepted stale edits have no optimistic conflict guarantee.

## Phase 5: User Story 5 - Access and accessibility (P1)

**Goal**: Ensure the view and its actions use existing roles, accessible controls and real authenticated gateway integration.

**Independent Test**: Sign in as reader and writer, inspect and change as permitted, exercise denied responses and navigate included controls using keyboard and accessible names.

### Tests for User Story 5

- [ ] T030 [P] [US5] Run the previously written `admin-frontend/tests/unit/ChatbotConfigurationAccess.spec.ts` cases from T008 and T022 for reader versus writer controls, denied reads/writes, clearing protected data and no success after denial.
- [ ] T031 [P] [US5] Run the previously written `admin-frontend/tests/unit/ChatbotConfigurationAccessibility.spec.ts` cases from T009 and T022 for keyboard navigation, named controls and textual instructions/errors in selection, details and configuration editing.

### Implementation for User Story 5

- [ ] T032 [US5] Verify real local `resource_access` role propagation and the fail-closed configured-client behavior already implemented in `admin-frontend/src/stores/userinfo.ts`; run `admin-frontend/tests/unit/userinfo.spec.ts` for missing configuration, missing entry, multiple entries and reader/writer roles without embedding secrets.
- [ ] T033 [US5] Apply and verify reader/write gating and accessible labels, keyboard interaction and non-color-only feedback in `admin-frontend/src/routes/chatbot-configurations.vue` and `admin-frontend/src/components/chatbot/`; rely on backend authorization, not only hidden buttons.
- [ ] T034 [US5] Exercise real writer and unprivileged browser sessions through the gateway using `specs/20261217-104442-admin-chatbot-config/quickstart.md`, following the reader check in T021; if write forwarding fails, correct the existing backend-route token relay in `stack/docker-compose.yml` and retest without exposing tokens or weakening backend security.
- [ ] T035 [US5] Run T030–T031 and existing `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigSecurityIntegrationTest.java` against the real filter chain; record local identity, optional permission-profile and gateway blockers rather than treating mocked roles as proof.

## Phase 6: User Story 3 - Remove inactive configurations (P2)

**Goal**: Allow confirmed removal of inactive configurations while protecting the active one.

**Independent Test**: Cancel then confirm an inactive deletion; attempt active deletion, including a configuration activated elsewhere, and verify preservation and explanatory feedback.

### Tests for User Story 3

- [ ] T036 [P] [US3] Create failing `admin-frontend/tests/unit/ChatbotConfigurationDelete.spec.ts` tests for confirmation/cancel, deletion and refresh, active-delete explanation, stale activation conflict, denied/failed deletion, failed refresh, preservation of other data, reader/writer visibility and keyboard-accessible named confirmation.

### Implementation for User Story 3

- [ ] T037 [US3] Add the writer-only inactive deletion action and accessible confirmation in `admin-frontend/src/components/chatbot/ChatbotConfigurationDelete.vue`, reusing `admin-frontend/src/components/common/YesNoDialog.vue` if suitable; enforce "Deleting an inactive configuration removes its assignments; deletion of an active configuration is rejected."
- [ ] T038 [US3] Integrate deletion, pending state and German confirmation/conflict messages in `admin-frontend/src/routes/chatbot-configurations.vue` and `admin-frontend/src/locales/de.json`; on rejected stale deletion refresh confirmed state without presenting success.
- [ ] T039 [US3] Run T036 and existing `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigManagementContractTest.java` and `ChatbotConfigConcurrencyIntegrationTest.java`; verify deletion removes assignments while preserving chatbot, model, tools and other configurations.

## Phase 7: User Story 4 - Manage tool assignments (P2)

**Goal**: Assign existing tools, toggle assignment state and remove assignments without altering underlying tools.

**Independent Test**: Add a tool by UUID, disable and enable it, try a duplicate while inactive, then remove the assignment and inspect preserved underlying data.

### Tests for User Story 4

- [ ] T040 [P] [US4] Create failing `admin-frontend/tests/unit/ChatbotToolAssignments.spec.ts` tests for add active by default, toggle, remove by assignment UUID, inactive duplicate, unknown tool, denial, stale/missing targets, failed changes, preservation of other assignments, reader/writer visibility and keyboard-accessible named controls.

### Implementation for User Story 4

- [ ] T041 [US4] Implement writer-only assignment controls and generated-client calls in `admin-frontend/src/components/chatbot/ChatbotToolAssignments.vue`: "One assignment per configuration/tool pair regardless of active state."; "Assigning a tool starts active; toggling changes only that assignment, and removal deletes only the assignment."; and "Referenced by assignments; adding or removing an assignment does not create or delete either entity." Enter canonical tool UUID and show tool name, server UUID and active/inactive status.
- [ ] T042 [US4] Integrate assignment actions, refresh/error states and German labels in `admin-frontend/src/routes/chatbot-configurations.vue` and `admin-frontend/src/locales/de.json`; prevent duplicate submissions and never report unconfirmed changes as successful.
- [ ] T043 [US4] Run T040 and existing `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotToolAssignmentContractTest.java` and `ChatbotToolAssignmentIntegrationTest.java`; verify duplicate/unknown errors and preservation of tool, server and other configurations.

## Phase 8: Polish & Cross-Cutting Verification

- [ ] T044 Run `admin-frontend/tests/unit/ChatbotConfigurationAccess.spec.ts`, `admin-frontend/tests/unit/ChatbotConfigurationAccessibility.spec.ts`, `admin-frontend/tests/unit/ChatbotConfigurationDelete.spec.ts` and `admin-frontend/tests/unit/ChatbotToolAssignments.spec.ts` for all role and keyboard behavior written before the corresponding controls; keep all prior scenarios passing.
- [ ] T045 Run `mvn spotless:check` and `mvn clean verify` from `admin-backend/` for `admin-backend/pom.xml`, including tests, PMD, SpotBugs and Find Security Bugs; fix failures and report any unavailable container/runtime prerequisite.
- [ ] T046 Run `npm run lint` and `npm run test` from `admin-frontend/` for `admin-frontend/package.json`; lint regenerates the client, checks formatting, ESLint and type safety; fix failures without hand-editing generated code.
- [ ] T047 Run the isolated end-to-end scenarios and real reader/writer gateway checks in `specs/20261217-104442-admin-chatbot-config/quickstart.md`, including backend OpenAPI/frontend-client compatibility, and record outcomes or blockers.
- [ ] T048 Conduct and record the usability checks in `specs/20261217-104442-admin-chatbot-config/spec.md` SC-001 and SC-004 with at least 10 authorized participants; do not count automated tests as human results.
- [ ] T049 Update `admin-backend/README.md` and `admin-frontend/README.md` to document catalogue authorization, 0–1.0 inclusive write validation and legacy values, generated-interface workflow, deployment order, required `VITE_ADMIN_ROLE_CLIENT_ID` matching backend `refarch.security.client-id`, and gateway token-relay configuration; coordinate the breaking write constraint with all existing admin-service writers before backend rollout.
- [ ] T050 Review `specs/20261217-104442-admin-chatbot-config/plan.md`, `contracts/` and the implementation for scope, accessible behavior, module boundaries, links and formatting; confirm no catalogue mutation, runtime change, tool execution or optimistic-lock guarantee was introduced.

## Dependencies & Execution Order

### Phase and story dependencies

- Setup T001–T002 → foundation T003–T004 → US1 T005–T021 and T051.
- US1 → US2, US3 and US4: all require selecting a chatbot and inspecting a configuration. US3/US4 can use pre-existing fixture configurations and do not require US2's create/edit feature. Serialize US4's T043 backend test execution with T022 because T022 edits `ChatbotToolAssignmentContractTest.java`.
- US5 uses US1 for read/access behavior and US2 for the writer-action example; T036/T040 write US3/US4 permission and accessibility tests before their controls, and T044 reruns all cases after those stories. Apply the same permission/accessibility rules while developing each story.
- T015 requires the implemented backend catalogue and a restarted backend, generates its client, and runs client compatibility tests before frontend integration. T024 then implements the US2 backend write change and regenerates backend OpenAPI and the frontend client again before US2 frontend work. T051 configures the CI build before T020 ships; T020 integrates T016–T019. T021 verifies reader gateway authentication before MVP. US3/US4 integration tasks both touch the route and locale files and must be serialized.
- Final T044–T050 follow all stories. Actual gateway and usability checks may block acceptance; report blockers rather than marking them passed. No bot-evaluation or runtime-activation gate applies.

### Within each story

- New behavior tests precede their associated implementation and must first fail for the intended behavior. Backend existing contract tests are reused, not deliberately broken; contract assertions updated for the explicitly changed temperature policy are expected to change. Generated-client compatibility tests in T015 run after generation and pass before frontend integration, while T005–T007 test the backend contract first.
- Repository/DTO → service → controller/security → generated interface → frontend integration. Within US2, validation → form/mutations → route. Within US3/US4, component → route integration.
- Story checkpoints execute both new and referenced existing tests. T045 and T046 are the full module verification gates, not substitutes for the targeted checkpoints.

### Parallel examples

- **US1**: After T004, write catalogue, security, OpenAPI, selection and detail tests T005–T009 in parallel; after those tests, T010 and T011 can proceed in parallel. After T015, T016–T019 work on separate files before T020 integrates them.
- **US2**: After US1, T022 and T023 tests can be written in parallel; form and mutation implementation can be split after validation T024, then integrated by T028.
- **US5**: After US2, T030 and T031 can run their separate pre-existing test files in parallel; the integration test T034 follows role/access implementation and local setup.
- **US3**: T036 frontend behavior tests can be developed alongside independent review of existing backend deletion coverage in `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigManagementContractTest.java`; T037 follows the tests, then T038 integrates.
- **US4**: T040 frontend behavior tests can be developed alongside independent review of `admin-backend/src/test/java/de/muenchen/oss/muchabo/chatbot/ChatbotToolAssignmentContractTest.java`; T041 follows the tests, then T042 integrates. Serialize T038 and T042 because both modify shared route and localization files.

## Implementation Strategy

### MVP first

1. Complete setup and shared error foundation.
2. Complete US1 including the backend catalogue, generated contract, reader access and frontend selection/detail behavior.
3. Stop and run T021 plus the applicable role/keyboard and real reader gateway checks for that read-only slice; do not claim the MVP usable if authentication is blocked, or claim write workflows or the full feature are complete.

### Incremental delivery

1. Add US2 create/edit/activation and independently validate with fixture data.
2. Complete US5 access/keyboard checks and real gateway identity forwarding; retain backend authorization for every release.
3. Add US3 deletion and US4 assignments independently using existing fixture configurations; write each story's access and accessibility tests before its controls.
4. Complete full module checks, browser integration, user studies, documentation and deployment coordination in Phase 8.

## Acceptance and Edge-Case Test Map

| Coverage | Tasks and test paths |
|----------|----------------------|
| US1 scenarios 1–6; empty list/no active selection, duplicate/empty versions, no tools/inactive tools, unavailable catalogue, changed selection and late responses | T005–T009, T015, T021: `ChatbotCatalogueContractTest.java`, `ChatbotCatalogueSecurityIntegrationTest.java`, `ChatbotCatalogueOpenApiContractTest.java`, `ChatbotSelection.spec.ts`, `ChatbotConfigurationView.spec.ts`, `ChatbotApiContract.spec.ts`, and existing `ActiveConfigurationContractTest.java`. |
| US2 scenarios 1–7; empty/whitespace strings, 20 Unicode code points, invalid Unicode, inclusive temperature boundaries, rounded out-of-range and underflow inputs, readable legacy values, missing/unknown model and rejected/failed changes | T022–T023, T029: `ChatbotConfigurationForm.spec.ts`, `ChatbotConfigurationMutation.spec.ts`, existing `ChatbotConfigManagementContractTest.java`, `ChatbotConfigManagementIntegrationTest.java`, `ChatbotConfigActivationContractTest.java`, `ChatbotToolAssignmentContractTest.java`, `ChatbotConfigOpenApiContractTest.java` and `ChatbotConfigConcurrencyIntegrationTest.java`. |
| US3 scenarios 1–3; active-after-selection, rejected stale delete, failure and preservation | T036, T039: `ChatbotConfigurationDelete.spec.ts`, existing `ChatbotConfigManagementContractTest.java` and `ChatbotConfigConcurrencyIntegrationTest.java`. |
| US4 scenarios 1–5; no tools, inactive duplicates, unavailable tool/assignment, failed/stale mutations | T040, T043: `ChatbotToolAssignments.spec.ts`, existing `ChatbotToolAssignmentContractTest.java` and `ChatbotToolAssignmentIntegrationTest.java`. |
| US5 scenarios 1–3; protected-data clearing, denied writes, accessibility across every action | T030–T031, T035, T044: `ChatbotConfigurationAccess.spec.ts`, `ChatbotConfigurationAccessibility.spec.ts`, existing `ChatbotConfigSecurityIntegrationTest.java`, plus catalogue security T006. |
| Independent service failure, rejected stale changes and failed refresh; real browser identity and contract compatibility | T008–T009, T023, T034, T036, T040, T047; test files above and `quickstart.md`. A successful stale edit is not misrepresented as a conflict. |
| FR-013 scope, module checks, usability SC-001/SC-004 and all other success criteria | T021, T029, T035, T039, T043–T050; specified backend/frontend suites, `quickstart.md`, and the actual 10-participant checks. |
