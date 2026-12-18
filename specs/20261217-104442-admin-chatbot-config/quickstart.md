# Quickstart: Validate Admin Chatbot Configuration

This guide is for the completed implementation. It does not imply the planned catalogue endpoint or view already exists. See [UI contract](contracts/admin-view.md), [catalogue contract](contracts/chatbot-catalogue.md), and [data model](data-model.md).

## Prerequisites

- Java 25, Maven, Node.js `>=26.13 <27`, npm `>=11.20 <12`, and Podman with Compose. Backend integration tests need a working Testcontainers-compatible Podman setup.
- An isolated local PostgreSQL database and local identity provider; never insert fixtures into shared or production data. Local reader and writer identities must have the existing corresponding roles. The local stack config defines `reader`/`reader` and `writer`/`writer`; verify deployment-specific identity provisioning separately.
- The backend's OpenAPI document and frontend generated client must be regenerated after the planned endpoint and write-validation changes are implemented. Set the non-secret frontend build setting `VITE_ADMIN_ROLE_CLIENT_ID` to the backend's `refarch.security.client-id` (the local profile uses `local`); absent or mismatched role-client configuration yields no frontend roles. The frontend depends on the backend contract, not private Java classes.

## Automated verification

From `admin-backend/`:

```sh
mvn test
mvn spotless:check
mvn clean verify
```

Backend tests must cover catalogue results and failures, reader/writer access, unauthorized access, security filter behavior and contract compatibility. The existing configuration tests remain applicable. The full verify command also runs configured static analysis and integration checks.

From `admin-frontend/`:

```sh
npm ci
npm run lint
npm run test
```

The frontend suite must cover all stories and important edge cases, including list and identifier entry, independent catalogue failure, asynchronous selection races, duplicate/empty versions, temperature boundaries and decimal rounding, legacy out-of-range values, creation/edit/activation/deletion, tool assignment lifecycle, rejected and failed mutations, permissions and keyboard/accessibility behavior. Confirm generated-client and service contract compatibility; mocked component tests alone do not verify deployed identity configuration.

## Local end-to-end setup

From `stack/`, start the local services and wait for initialization and health checks:

```sh
podman compose up -d postgres keycloak init-keycloak refarch-gateway
```

From `admin-backend/`, start the backend with the local profile. Leave it running so Flyway initializes the local schema:

```sh
SSO_URL=http://localhost:8100 mvn spring-boot:run -Dspring-boot.run.profiles=local
```

In another `admin-backend/` terminal regenerate the API document after the backend implementation:

```sh
mvn springdoc-openapi:generate
```

From `admin-frontend/`, regenerate the client and run the view:

```sh
npm ci
npm run pre-build
VITE_BASE_API_PATH=/api/backend VITE_ADMIN_ROLE_CLIENT_ID=local npm run dev
```

Use the application through the gateway at `http://localhost:8083/`, with the local identity provider configured and gateway-to-host connectivity available. Do not edit generated API or client files by hand.

### Isolated fixture data

After the backend has initialized the schema, from `stack/` add a chatbot, model, server and tool to the **local disposable database only**:

```sh
podman compose exec -T postgres psql -U admin -d postgres -c "INSERT INTO chatbot (id, name) VALUES ('22222222-2222-4222-8222-222222222222', 'Spec validation chatbot') ON CONFLICT (id) DO NOTHING"
podman compose exec -T postgres psql -U admin -d postgres -c "INSERT INTO model (id, model_name) VALUES ('33333333-3333-4333-8333-333333333333', 'spec-validation-model') ON CONFLICT (id) DO NOTHING"
podman compose exec -T postgres psql -U admin -d postgres -c "INSERT INTO mcp_server (id, name, url) VALUES ('44444444-4444-4444-8444-444444444444', 'Spec validation server', 'http://localhost:9999') ON CONFLICT (id) DO NOTHING"
podman compose exec -T postgres psql -U admin -d postgres -c "INSERT INTO mcp_tool (id, mcp_server_id, name) VALUES ('55555555-5555-4555-8555-555555555555', '44444444-4444-4444-8444-444444444444', 'Spec validation tool') ON CONFLICT (id) DO NOTHING"
```

These commands do not overwrite existing IDs. If fixture IDs or the unique model name already refer to other data, use a fresh isolated database or distinct values. The server URL is a placeholder; the view must not execute the tool.

## End-to-end acceptance

1. Sign in as a writer. Find the fixture chatbot from the list and by UUID; both open the same initially empty configuration view. Check that a list failure does not prevent UUID entry.
2. Create two configurations using the fixture model UUID, including duplicate or empty version labels. Verify creation is inactive with no tools. Edit one, activate it, then activate the other; verify details and the sole active selection after reload.
3. Verify 0 and 1.0 are accepted on creation and update, and values just below 0 or above 1 are rejected without a change. Inspect a separately provisioned legacy out-of-range record and verify it stays readable and unchanged until explicitly corrected. Assign the fixture tool UUID, disable and re-enable it, and remove it. A second assignment of the same tool, including while inactive, is rejected. Confirm the underlying tool and other configurations remain.
4. Cancel an inactive deletion, then confirm it and verify removal. Attempt deletion of the active configuration and verify the explanation. Try invalid model, non-finite/underflow temperature, overlong version and unknown UUID input; no failed operation is shown as saved.
5. Sign in as a reader: inspect the same details and confirm no write controls are offered. Check denial/failure messages, keyboard navigation and accessible names. Check that failed or late responses cannot show a different chatbot's data as current.

To provision the legacy record mentioned in step 3, after completing step 1 and creating the fixture model, run this from `stack/` against the **disposable local database only**:

```sh
podman compose exec -T postgres psql -U admin -d postgres -c "INSERT INTO chatbot_config (id, chatbot_id, model_id, prompt, temperature, version) VALUES ('66666666-6666-4666-8666-666666666666', '22222222-2222-4222-8222-222222222222', '33333333-3333-4333-8333-333333333333', 'Legacy validation', 1.5, 'legacy') ON CONFLICT (id) DO NOTHING"
```

Check the legacy record is displayed as 1.5, can be activated without a silent change, and requires an in-range value when its full edit is saved. Use distinct fixture IDs in a fresh local database if these IDs already exist.

For SC-001 and SC-004, run the specified independent usability checks with at least 10 authorized participants and record unassisted completion; automated tests alone do not establish those rates. Record any fixture provisioning, identity or container blockers instead of reporting unexecuted checks as passed.
