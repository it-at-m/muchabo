# Quickstart: Validate Chatbot Configuration Management

This feature provides backend APIs only; it does not include an administration screen or
runtime integration. Its acceptance scenarios are verified by automated behavior tests.

## Automated acceptance

The behavior tests use PostgreSQL through Testcontainers and test JWT identities. They cover
the API contract, authorization, validation and rollback, migration behavior, concurrent
activation and assignment operations, and preservation of unrelated data.

From `admin-backend/`, run:

```sh
mvn test
mvn spotless:check
mvn clean verify
```

The contract and integration tests use mocked JWT identities; they verify the backend's
reader/writer authorization behavior, not a deployment's Keycloak client or token provisioning.
Deployment identity setup and runtime adapter integration are outside this feature's acceptance
scope.

## Optional local OpenAPI generation

To inspect or regenerate the OpenAPI document from a locally running backend, use the existing
Podman stack and local profile. From `stack/`:

```sh
podman compose up -d postgres keycloak init-keycloak
```

After PostgreSQL and Keycloak are ready, from `admin-backend/` start the backend:

```sh
SSO_URL=http://localhost:8100 mvn spring-boot:run -Dspring-boot.run.profiles=local
```

Then, from another terminal in `admin-backend/`, run:

```sh
mvn springdoc-openapi:generate
```

Review `api-spec/admin-backend.yaml`; do not edit the generated file manually. Local catalogue
fixtures or human administrator workflows are not prerequisites for the automated acceptance
tests or OpenAPI generation.
