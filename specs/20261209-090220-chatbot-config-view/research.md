# Research: Chatbot Configuration View

## Existing service and interface conventions

**Decision**: Extend `admin-backend/` with controller, service, repository and request/response DTOs, using Spring MVC, Data JPA, existing method-level role checks and Springdoc. Map response DTOs inside service transactions; open-in-view is disabled. Controllers and DTOs remain the OpenAPI source of truth; regenerate, never hand-edit, `admin-backend/api-spec/admin-backend.yaml`.

**Rationale**: `theentity/TheEntityController.java` and `TheEntityService.java` establish these conventions; `application.yml` disables open-in-view and the component README requires generated API documentation. Core entities currently have no management endpoints.

**Alternatives considered**: A new framework or returning JPA entities directly adds dependencies or leaks private persistence models across module boundaries.

## Active selection and concurrency

**Decision**: Add a Flyway migration adding `chatbot_config.is_active NOT NULL DEFAULT FALSE` and a PostgreSQL partial unique index on `chatbot_id WHERE is_active`. Serialize configuration activation, deletion, edits and assignment writes through a pessimistic write lock on the owning chatbot row. Validate ownership before mutation, deactivate and flush the previous selection before activating the target, and commit atomically. Make activation of the already active configuration a no-op. Use the same lock for active deletion checks; rollback on any failure.

**Rationale**: The existing schema has no active selection, allows multiple configurations and duplicate labels, and the partial index protects the at-most-one invariant even under concurrent writers. A parent lock also handles the case where no active configuration exists and serializes activation against deletion and ordinary JPA updates that might otherwise write a stale active flag. Existing configurations remain inactive after migration.

**Alternatives considered**: Selecting newest or interpreting the version label contradicts explicit selection. A nullable active configuration reference on the chatbot can enforce ownership with a composite foreign key but adds circular relationships and migration complexity. An application lock alone cannot enforce uniqueness against other database writers. Direct database writers must still honor the parent-lock protocol to preserve active-delete semantics; the index alone does not enforce that rule.

## Tool assignments and validation

**Decision**: Reuse the existing `chatbot_tool` association and unique `(chatbot_config_id, mcp_tool_id)` constraint, preserving its default active state and cascades. Translate duplicate-constraint races to a safe conflict. Validate mandatory fields and version length without introducing text-minimum or temperature-range rules. The JSON boundary accepts finite JSON numbers representable by the existing `Double` field; non-finite historical values cannot be represented as JSON numbers and produce a safe retrieval failure rather than an invalid success response.

**Rationale**: `V002__Project_Init.sql` and `V003__Add_MCP.sql` define the existing relationships, identity, duplicate and deletion behavior; JSON has no NaN or infinity literals. `specs/001-specify-core-domain/spec.md` does not guarantee non-finite domain behavior.

**Alternatives considered**: A new assignment table duplicates existing constraints; uniqueness based on labels or excluding inactive assignments breaks the domain. Arbitrary numeric bounds would add an unsupported domain rule.

## Security and failure representation

**Decision**: Require authenticated JWTs and reuse reader/writer role semantics at service methods: reader or writer for reads, writer for changes. Explicitly document structured, safe error codes for unknown chatbot versus missing active configuration, invalid input, conflict and server failure. Verify actual CSRF behavior with integration tests and apply only a narrowly scoped, documented exemption if needed and supported by the deployed security setup; do not presume the README's `refarch.security.csrf-whitelisted` property is wired in this repository.

**Rationale**: `SecurityConfiguration.java` requires authentication, `Authorities.java` establishes role checks, and FR-003/FR-011 require distinct errors without unauthorized disclosure. The checked-in security configuration does not visibly configure the README's named CSRF property.

**Alternatives considered**: Anonymous active lookup or blanket CSRF disabling violates the existing security context. Depending on exception-message exposure is unreliable and can leak internal detail.

## Runtime compatibility

**Decision**: Use `GET /chatbots/{chatbotId}/configuration` and include `model.modelName`, `prompt`, and `temperature`, compatible in shape with the *proposed* runtime lookup. The active view returns additional required identifiers and assignments. The admin endpoint's documented contract is authoritative for this feature. Runtime credentials, generated clients and adapters are outside this feature.

**Rationale**: `specs/002-minimal-agent-runtime/contracts/admin-configuration.md` proposes this path and shape but explicitly says it was not yet agreed or implemented. The runtime requires a nonempty model name and finite temperature and falls back if the response is unusable; existing admin domain rules permit an empty model name.

**Alternatives considered**: Changing the runtime, its public contract or client during this feature violates backend-only scope. Treating the proposal as an already deployed integration would be inaccurate; this feature does not require runtime agreement or integration.

## Testing and deployment

**Decision**: Exercise authorization and endpoint behavior with Spring tests and real PostgreSQL/Testcontainers migration tests; use synchronized, independent transactions for concurrent activation, edit and delete races. Explicitly run migration tests against the Flyway-managed schema, because `application-test.yml` sets Hibernate `create-drop`. Run the component's Maven verification and generated OpenAPI workflow.

**Rationale**: `CoreDomainSchemaIntegrationTest.java` already tests migrations against PostgreSQL. Only the migrated schema supplies the partial unique index and real database concurrency behavior.

**Alternatives considered**: Mock-only or Hibernate-generated schema tests cannot prove migration correctness, PostgreSQL constraints or locking. No new testing dependency is required.
