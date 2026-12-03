# Quickstart: Validate Configured Chatbot Creation

**Status**: The draft endpoints and contract are implemented in the working tree. The full quality gates and generated frontend/provider test are not yet verified. Creation uses admin-owned local validation, not a running runtime or external validator.

## Prerequisites

- JDK 25, Maven, the Node/npm versions required by `admin-frontend/package.json`, and a working Docker daemon for PostgreSQL Testcontainers.
- Admin-owned DTOs and their generated OpenAPI, generated frontend and runtime models, and the single set of valid/invalid contract fixtures delivered with this feature; a valid existing model and, for tool tests, two existing MCP tools.
- Admin reader and writer authentication for secured tests; use the existing test security configuration for automated tests. Do not use the `no-security` profile as proof of authorization.
- Verify the working-tree package migration with a clean build, scanning, integration tests and configuration review; non-clean compile, mapper and PostgreSQL integration tests have passed, but the clean build remains pending.
- For automated tests, create the required model, server and tools as isolated PostgreSQL test fixtures using the existing entities; current local test data does not provide them. Do not insert fixtures into a shared production database.

**Environment check (2026-12-01)**: Java 25.0.4.1, Maven 3.9.16, Node 26.13.0, npm 11.20.0 and uv 0.10.9 are available. The `docker` CLI is not on PATH, but Testcontainers connected to the Docker daemon through its Windows named pipe. The admin source contains no references to the old Java package; a clean build and runtime scanning still require verification.

**Schema baseline (2026-12-01)**: `mvn -Dtest=CoreDomainSchemaIntegrationTest test` passed all 8 tests against Flyway-managed PostgreSQL using Testcontainers.

**Tool and contract verification (2026-12-02)**: After reference locking and the special 409 response were removed, 26 admin contract, tool, service and persistence tests passed, including OpenAPI export. The frontend client was regenerated; the frozen runtime contract tests passed 13 cases with two not-applicable cases skipped. The generated frontend/provider harness has been written but has not been executed. Real deployed Keycloak signature and gateway/CSRF evidence remain unverified.

**Environment limitation**: The current session denied shell execution, so the new harness, the complete quality gates, and their red/green evidence could not be run. On this Windows environment Testcontainers previously used `DOCKER_HOST=npipe:////./pipe/podman-machine-default`.

## Verify

From `admin-backend/`, run the existing schema baseline:

```bash
mvn -Dtest=CoreDomainSchemaIntegrationTest test
```

After implementation, install frontend dependencies from `admin-frontend/` before running backend tests:

```bash
npm ci
```

Run all backend tests and quality gates from `admin-backend/`:

```bash
mvn clean verify
```

With the local stack and admin backend running with API documentation enabled on port 8086, generate OpenAPI from `admin-backend/`:

```bash
mvn springdoc-openapi:generate
```

Then, from `admin-frontend/`, generate the client:

```bash
npm run pre-build
```

Run the dedicated generated-client contract test from `admin-backend/` after the client has been generated:

```bash
mvn -Dtest=FrontendContractIntegrationTest -Dfrontend.contract=true test
```

The harness is intended to start a real provider and Flyway-managed PostgreSQL container, seed isolated model/tools, launch the dedicated Node-environment Vitest suite, and tear both down. Its test decoder exercises role authorization but does not prove real JWT signatures, Keycloak or the gateway/CSRF path; verify those separately. The dedicated suite is excluded from ordinary frontend unit tests and must also run as an explicit CI job; missing provider or skipped execution is a failure.

From `admin-frontend/`, run the remaining checks:

```bash
npm run lint
npm run test
```

From `muchabo-backend/`, after the runtime consumer and committed lockfile are added, run its contract tests with the project's frozen environment:

```bash
uv sync --frozen
uv run --frozen pytest
```

The automated suite must exercise the proposed [administrative contract](contracts/admin-chatbot.md) using PostgreSQL with Flyway migrations and real authorization filters. Test decoders do not substitute for verification of deployed JWT and gateway security. Verify:

1. A writer creates a chatbot with an existing model and no tools, then a reader retrieves it: IDs, name, configuration values, model and timestamp agree.
2. Create with two tools: omitted active state yields active, explicit false remains inactive; referenced model and tools remain unchanged.
3. Missing/oversized/invalid fields, unknown references, duplicate tools, invalid admin-defined configuration and a simulated local validation failure each reject creation without any new records.
4. Inject a persistence failure; verify all-or-nothing results and safe errors. Concurrent reference changes have no special ordering guarantee and remain subject to existing database cascades.
5. Unauthenticated and reader-only creation attempts fail; unauthorized retrieval fails; an unknown ID gives not-found. Verify roles, permission authorities and CSRF with real security filters. At DEBUG and with request logging enabled, verify errors and logs contain no prompt, identity, token or cookie values in the request, NFC and permissions paths.
6. Create two same-named chatbots and use repeated version labels; retrieve a chatbot with multiple configurations without treating any as automatically active or published.
7. Run consumer/provider contract tests on both sides using the single admin-owned fixture set, including non-OpenAPI rules and local-validation fail-closed behavior. Exercise the actual generated frontend client against the running provider for success and errors; confirm OpenAPI and generated frontend/runtime models match the implemented contract.
8. Verify MapStruct-generated nested mappings and the exact round-trip of literal decomposed Unicode and equivalent escaped JSON, with validation and reference resolution separate from mapping.

For the usability criterion, conduct the five-minute first-attempt exercise described in the specification with representative administrators and prepared model/tool references. Report the number of participants, successful first attempts and elapsed times; it is not established by automated tests.
