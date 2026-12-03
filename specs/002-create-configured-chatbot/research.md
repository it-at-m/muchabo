# Research: Create a Configured Chatbot

**Status**: Reviewed 2026-12-01 against constitution 3.1.0 and the current working tree. Contract delivery and verification are implementation work, not an external runtime-owned prerequisite.

## Shared configuration validation

- **Decision**: Define authoritative bot-spec DTOs and constraints in the admin backend; validate locally with Bean Validation and publish the contract through generated OpenAPI. Generate frontend API/types using the existing generator. Add a minimal runtime consumer generated from OpenAPI where supported and enforce every authoritative constraint, including non-OpenAPI semantics, using Pydantic and contract tests with one fixture source. Validate the resolved model/tool/server representation without locking referenced records. Reject safely if local validation cannot complete.
- **Rationale**: Constitution 3.1.0 explicitly makes the admin backend the single source of truth and requires consumers to use the same contract. The runtime is currently only a scaffold; the admin-defined contract, mapping and runtime consumer are delivered in this feature rather than assumed to preexist. SQL and JPA constraints alone are not the contract, and an all-rejecting validator cannot satisfy successful creation. OpenAPI Generator's existing frontend configuration already consumes `admin-backend/api-spec/admin-backend.yaml`; Python model generation must be checked against the repository's pinned generator and real constraint parity.
- **Alternatives considered**: A remote runtime validator or runtime-owned source reverses the constitutional ownership and adds an unnecessary network dependency; independent Java/Python schemas drift. OpenAPI generation alone cannot prove semantic parity: document non-expressible rules in the authoritative admin contract and exercise them on both sides. Python changes require committed lockfiles and frozen `uv` operations; the runtime currently has no committed `uv.lock`. Preserve the default prohibition on inventing prompt or temperature limits.

## Authoritative contract and consumption

- **Decision**: Define request and resolved configuration DTOs in the admin backend, reusing shared fields and constraints rather than copying them. The resolved contract carries model identity and name, prompt, temperature, version and tool identities, names, active states and server identity/address. Administrative references are resolved by the service; MapStruct maps the resulting DTO. Publish the contract through the admin OpenAPI and reuse it in the creation result and retrieval. Generate frontend types and use a generated Python model where supported; test actual runtime validation, not just fixture equality.
- **Rationale**: Administrative IDs alone cannot identify a model or server to a runtime that cannot read the admin database. Define and document the closest mapping of these fields to actual Pydantic AI agent-spec concepts, without inventing missing agent configuration. The currently available fields define the present administrative contract but do not establish model availability, an executable agent specification or publication. The runtime consumes this contract model; its future authenticated published-spec API and request-time loading are outside this feature and require immutable version identity and a consumer migration.
- **Alternatives considered**: A second hand-maintained runtime schema, a fake executable-spec claim, or exposing drafts as published versions would violate single-source-of-truth, scope or lifecycle requirements. No agent loop, activation or extra runtime endpoint is added now.

## Frontend/provider contract test

- **Decision**: Implement T048 using a concrete JUnit/Spring Boot harness with Flyway PostgreSQL Testcontainers and a real generated TypeScript client executed by a dedicated Node-environment Vitest suite. The harness owns test data, test principals, provider lifecycle, timeout and teardown; frontend tests consume shared public fixtures and never query the database directly. Run the harness explicitly in CI after OpenAPI/client generation, separately from ordinary frontend unit tests.
- **Rationale**: The existing frontend Vitest setup does not start a backend, and the existing backend test profile uses generated schema unless explicitly overridden. A live provider, generated serializer and real response parsing verify both sides of the introduced interface. Reuse the existing test decoder and security filters for contract tests, while separate security/gateway checks must cover validated JWTs and browser/CSRF behavior; a mock decoder does not establish those properties.
- **Alternatives considered**: Mocking HTTP responses cannot establish provider compatibility. Introducing another test framework or a production test-auth endpoint adds unnecessary machinery. A dedicated CI invocation must fail rather than silently skipping provider tests when the service is absent.

## Scoped obligations and merge checks

- **Decision**: Do not make separate Pydantic agent mapping, Python CI/container cleanup or chat-frontend ESLint features prerequisites for starting this work. Record their applicable constitutional checks as unresolved merge-time obligations rather than claiming they pass or adding them to this feature's task dependencies.
- **Rationale**: This feature delivers draft administration and a contract consumer, not agent execution. Constitution 3.1.0 still requires bot specs to map as directly as possible to Pydantic AI agent specs, frozen `uv` operations, and passing frontend quality gates. Existing CI/container paths and the chat frontend do not yet demonstrate all of those obligations.
- **Alternatives considered**: Bundling all three separate features here disregards the requested scope; waiving constitutional checks or declaring them passed without evidence is not permitted.

### Agent-spec context

The upstream [Pydantic AI AgentSpec documentation](https://pydantic.dev/docs/ai/core-concepts/agent-spec/) describes `model`, `instructions`, `model_settings` and `capabilities`; its [MCP capability](https://pydantic.dev/docs/ai/capabilities/mcp/) supports server URLs and `allowed_tools`. These are possible counterparts for the existing model, prompt, temperature and active tool assignments, not proof of an executable mapping. In particular, Agent instructions and a system prompt need not have identical history semantics. This draft-only feature does not implement agent execution; the constitutional mapping remains unverified and is not presented as a completed check or a separate-feature prerequisite for starting work.

## Package and runtime discovery

- **Decision**: Use the current `de.muenchen.oss.muchabo` working-tree package; verify the uncommitted migration's component/entity/repository scanning, imports, generated code, tests and configuration before release.
- **Rationale**: The application and entities now declare the constitutionally required package. `mvn -DskipTests compile` passed and `mvn -Dtest=TheEntityMapperTest test` passed two tests on 2026-12-01; neither command was a clean integration verification. `admin-backend/src/main/resources/application-local.yml` still has an old logging namespace. Docker was unavailable to run PostgreSQL integration tests.
- **Alternatives considered**: Treating the old mismatch as an existing blocker ignores current source; declaring the migration completely verified from a non-clean compile and mapper tests would be premature. Preserve the user's staged and unstaged migration changes.

## DTO mapping

- **Decision**: Use MapStruct-generated DTO/domain mappings wherever supported; keep validation, database reference resolution and transaction orchestration outside mapping. Document and test any mapping logic MapStruct cannot handle.
- **Rationale**: The current constitution explicitly requires MapStruct and separation from validation. The existing `theentity/dto/TheEntityMapper.java` and Maven annotation processor demonstrate the local pattern. The working-tree constitution states version 3.1.0 and amended date 2026-12-01; maintainer approval is not established by this review.
- **Alternatives considered**: Choosing manual mapping merely because it is shorter conflicts with the updated fixed decision. A generic mapping abstraction is not required.

## Admin interaction and persistence

- **Decision**: Use Spring MVC request/response DTOs, `@Valid`, method-authorized service operations, Spring Data repositories and one transaction to save chatbot, one configuration and assignments. Map responses while associations are loaded; open-in-view is disabled. Use a read transaction for retrieval. Resolve references using standard `findById` without explicit locks.
- **Rationale**: Existing patterns are in `theentity/TheEntityController.java`, `theentity/TheEntityService.java` and `theentity/dto/`; JPA and validation are already dependencies. `V002__Project_Init.sql` and `V003__Add_MCP.sql` provide the existing columns, foreign keys and pair uniqueness. Tool deletion cascades to assignments. Separate saves without one transaction allow orphaned partial work.
- **Alternatives considered**: Reimplementing persistence, adding a generic repository layer, or explicit reference locking adds complexity without a current requirement. Database foreign keys do not prevent a later cascading tool deletion from removing assignments; this is existing behavior. Additional migration is not justified by the current model.

## Configuration retrieval

- **Decision**: Return all configurations for the identified chatbot and let the caller identify the created initial configuration by ID. Do not claim ordering or derive active/latest status.
- **Rationale**: The data model permits multiple configurations, duplicate version labels and chatbots without configurations, with no persisted initial or active marker. A list preserves the created record without inventing a lifecycle.
- **Alternatives considered**: Select by timestamp/version or add a new active flag: both add semantics unsupported by the specification and model.

## Security, privacy and errors

- **Decision**: Use `@PreAuthorize`, with writer creation and reader/writer retrieval, and define/test corresponding least-privilege permission authorities for the optional permissions profile. Keep CSRF enabled unless a reviewed exception is explicitly configured. Define safe Spring error handling and structured diagnostics without prompts, request bodies, secrets or unmasked personal data.
- **Rationale**: `security/Authorities.java` only defines example-entity role rules; the optional permissions converter supplies permission authorities, not those roles. `RequestResponseLoggingFilter.java` logs usernames when enabled; `nfcconverter/NfcHelper.java` logs input/normalized request data at DEBUG, including possible headers and cookies, and `KeycloakPermissionsAuthoritiesConverter.java` logs token subjects and permission responses. Remove or mask sensitive data in these paths and test at DEBUG with recognizable markers. The required `no-security` local profile was not found in the admin backend and must be verified and established without treating it as a production security test. No project-wide safe error representation was established; define and test one using existing Spring facilities.
- **Alternatives considered**: Controller-only authorization misses service entry points; disabling security globally or relying on the local profile would not satisfy constitutional access controls. Echoing rejected input in errors or logs risks disclosure.

## Input fidelity and concurrency

- **Decision**: Preserve decoded submitted strings exactly for this feature, as required by the submitted-value acceptance scenarios, and test literal decomposed Unicode and JSON-escaped equivalents. Review and adjust the NFC request path as needed without weakening its security controls. No special ordering or snapshot guarantee is required for concurrent reference changes.
- **Rationale**: The existing NFC filter normalizes raw JSON text before parsing, which can alter literal strings but not equivalently escaped JSON. Existing tool/server foreign-key cascades permit deletion of assignments.
- **Alternatives considered**: Silently returning normalized values contradicts exact submitted-value verification; promising assignments survive independent deletion contradicts existing cascade behavior.

## Verification and documentation

- **Decision**: Test request validation and service logic, full authenticated HTTP behavior, and committed/rolled-back state against Flyway-managed PostgreSQL with Testcontainers; test the eventual shared-schema contract on both sides. Run `mvn clean verify` and document administrative behavior through OpenAPI and component guidance. Keep activation/evaluation outside this feature, with evaluation mandatory before any later activation.
- **Rationale**: `CoreDomainSchemaIntegrationTest.java` already tests real migrations; `TheEntityIntegrationTest.java` demonstrates HTTP and security testing. The default test profile uses generated schema and is insufficient alone for persistence constraints. The constitution requires acceptance/edge-case traceability, quality checks and cross-interface contracts.
- **Alternatives considered**: Mock-only or in-memory database tests cannot establish PostgreSQL transaction, cascade or concurrency behavior. No new test framework is justified.
