# Quickstart: Validate Chatbot Configuration Management

These acceptance steps use a disposable test environment, not production. The [contract](contracts/admin-chatbot-configuration.md) defines responses and errors; [data-model.md](data-model.md) explains activation and locking.

## Acceptance status

Automated PostgreSQL-backed contract, concurrency and security tests passed for the implemented
API. The controlled manual exercise below, including ten lookups and two independent human
administrators, has **not** been performed and still requires appropriate identities and fixtures.
The automated tests use mocked JWTs and do not replace this acceptance exercise.

## Prerequisites and startup

- Java 25, Maven, `curl`, `jq`, and a running container engine accessible to Testcontainers; use Podman as required by repository guidance and configure its Testcontainers compatibility for your environment.
- An isolated PostgreSQL database, identity provider and admin service configuration as described in `admin-backend/README.md` and `admin-backend/src/main/resources/application-local.yml`. Provision an existing chatbot, model, server and tool in the isolated database; catalogue creation is outside this feature.
- Obtain bearer tokens for two distinct administrators with the `writer` role and one caller with the `reader` role. Service-to-service token provisioning is deployment-specific. If the deployed security filter requires CSRF tokens for these calls, acquire and supply them according to that deployment's security configuration; the real filter behavior must be tested rather than assumed.
- For the local stack, from `stack/` with a working Podman Compose provider, start the dependencies:

  ```sh
  podman compose up -d postgres keycloak init-keycloak
  ```

  Wait for PostgreSQL and Keycloak readiness and successful Keycloak initialization. The checked-in local test data seeds only the example entity, so chatbot, model and tool records must be provisioned separately.
- From `admin-backend/`, run the application once dependencies are available:

  ```sh
  SSO_URL=http://localhost:8100 mvn spring-boot:run -Dspring-boot.run.profiles=local
  ```

  The `SSO_URL` override targets Keycloak from a host-launched JVM; the local profile defaults to the container hostname `keycloak`. The service defaults to `http://localhost:8086`; adjust datasource, SSO and other settings for the disposable environment. Flyway applies schema migrations at startup. Verify existing configurations remain inactive after the upgrade.

## Automated verification

Run from `admin-backend/` after implementing the tests:

```sh
mvn test
mvn spotless:check
mvn clean verify
```

Expected: all established and new behavior tests pass, including read/write authorization, Flyway upgrade, duplicate-assignment handling, transaction rollback, concurrent activation, activation versus deletion/edit and direct uniqueness enforcement. PostgreSQL migration tests must run Flyway and schema validation explicitly: the standard test profile's `create-drop` schema alone cannot verify the migration/index. The existing integration tests use a mocked JWT decoder; their `Bearer reader`/`Bearer writer` test tokens are not real Keycloak tokens. `mvn clean verify` runs the configured quality checks and tests; use `mvn spotless:apply` only if formatting is needed, then review changes.

With the local service running, generate and review the admin OpenAPI as documented in `admin-backend/README.md`:

```sh
mvn springdoc-openapi:generate
```

Do not edit `admin-backend/api-spec/admin-backend.yaml` manually.

## Manual end-to-end exercise

These Bash commands assume a bearer-only setup that accepts changing requests without a CSRF token. If the actual filter chain requires one, add its token/header and cookie to each write request, including denied requests, so CSRF rejection does not mask authorization checks. Use two distinct people and tokens; each administrator runs the same exercise independently, without assistance. Set these values for the isolated environment; do not paste tokens into tracked files or logs:

```sh
export BASE_URL=http://localhost:8086
export CHATBOT_ID='<existing-chatbot-uuid>'
export EMPTY_CHATBOT_ID='<existing-chatbot-with-no-active-config-uuid>'
export UNKNOWN_CHATBOT_ID='<valid-uuid-not-in-database>'
export MODEL_ID='<existing-model-uuid>'
export EXPECTED_MODEL_NAME='<existing-model-name>'
export MISSING_MODEL_ID='<valid-model-uuid-not-in-database>'
export TOOL_ID='<existing-tool-uuid>'
export SERVER_ID='<tool-server-uuid>'
export EXPECTED_TOOL_NAME='<existing-tool-name>'
export WRITER_ONE_TOKEN='<first-administrator-token>'
export WRITER_TWO_TOKEN='<second-administrator-token>'
export READER_TOKEN='<reader-bearer-token>'
```

Use `set -e` to stop on failed checks. The helper checks status and, where specified, the safe application error code. Security-filter 401/403 responses need not have a JSON error body.

```sh
set -euo pipefail

expect_status() {
  local expected_status="$1" expected_code="$2" body status
  shift 2
  body=$(mktemp)
  status=$(curl -sS -o "$body" -w '%{http_code}' "$@")
  if [ "$status" != "$expected_status" ]; then
    printf 'Expected HTTP %s, got %s\n' "$expected_status" "$status" >&2
    rm -f "$body"
    return 1
  fi
  if [ -n "$expected_code" ] && ! jq -e --arg code "$expected_code" '.code == $code' "$body" >/dev/null; then
    printf 'Expected error code %s\n' "$expected_code" >&2
    rm -f "$body"
    return 1
  fi
  if { [ "$expected_status" = 401 ] || [ "$expected_status" = 403 ]; } &&
    grep -Fq -e 'Answer clearly.' -e 'Updated prompt.' -e "$LAST_ACTIVE_ID" "$body"; then
    printf 'Protected configuration content appeared in a denied response\n' >&2
    rm -f "$body"
    return 1
  fi
  rm -f "$body"
}
```

Each administrator uses their own token to create two inactive versions with the same label, inspect and update one, add/deactivate/remove a tool, activate both in turn, and delete the now-inactive first version. The checks also verify that active deletion and an inactive duplicate assignment are rejected.

```sh
run_admin_exercise() {
  local token="$1" collection payload first second first_id second_id created_at updated
  local tool_payload assignment assignment_id detail listing
  collection="$BASE_URL/chatbots/$CHATBOT_ID/configurations"
  payload=$(jq -n --arg model "$MODEL_ID" '{modelId:$model,prompt:"Answer clearly.",temperature:0.2,version:"1"}')
  first=$(curl --fail-with-body -sS -H "Authorization: Bearer $token" -H 'Content-Type: application/json' -d "$payload" "$collection")
  second=$(curl --fail-with-body -sS -H "Authorization: Bearer $token" -H 'Content-Type: application/json' -d "$payload" "$collection")
  first_id=$(printf '%s' "$first" | jq -er '.id')
  second_id=$(printf '%s' "$second" | jq -er '.id')
  created_at=$(printf '%s' "$first" | jq -er '.createdAt')
  test "$first_id" != "$second_id"
  printf '%s' "$first" | jq -e '.active == false and .version == "1" and .tools == []' >/dev/null
  printf '%s' "$second" | jq -e '.active == false and .version == "1" and .tools == []' >/dev/null
  listing=$(curl --fail-with-body -sS -H "Authorization: Bearer $token" "$collection")
  printf '%s' "$listing" | jq -e --arg a "$first_id" --arg b "$second_id" 'any(.[]; .id == $a and .version == "1") and any(.[]; .id == $b and .version == "1")' >/dev/null

  payload=$(jq -n --arg model "$MODEL_ID" '{modelId:$model,prompt:"Updated prompt.",temperature:0.5,version:"1"}')
  updated=$(curl --fail-with-body -sS -X PUT -H "Authorization: Bearer $token" -H 'Content-Type: application/json' -d "$payload" "$collection/$first_id")
  printf '%s' "$updated" | jq -e --arg id "$first_id" --arg created "$created_at" '.id == $id and .createdAt == $created and .prompt == "Updated prompt." and .temperature == 0.5 and .active == false' >/dev/null
  curl --fail-with-body -sS -H "Authorization: Bearer $token" "$collection/$first_id" | jq -e '.prompt == "Updated prompt."' >/dev/null

  tool_payload=$(jq -n --arg tool "$TOOL_ID" '{toolId:$tool}')
  assignment=$(curl --fail-with-body -sS -H "Authorization: Bearer $token" -H 'Content-Type: application/json' -d "$tool_payload" "$collection/$first_id/tools")
  assignment_id=$(printf '%s' "$assignment" | jq -er '.id')
  printf '%s' "$assignment" | jq -e --arg tool "$TOOL_ID" --arg server "$SERVER_ID" --arg name "$EXPECTED_TOOL_NAME" '.toolId == $tool and .serverId == $server and .toolName == $name and .active == true' >/dev/null
  curl --fail-with-body -sS -X PUT -H "Authorization: Bearer $token" -H 'Content-Type: application/json' -d '{"active":false}' "$collection/$first_id/tools/$assignment_id" | jq -e '.active == false' >/dev/null
  expect_status 409 TOOL_ALREADY_ASSIGNED -H "Authorization: Bearer $token" -H 'Content-Type: application/json' -d "$tool_payload" "$collection/$first_id/tools"

  curl --fail-with-body -sS -X PUT -H "Authorization: Bearer $token" "$collection/$first_id/activation" | jq -e --arg id "$first_id" '.id == $id and .active == true' >/dev/null
  detail=$(curl --fail-with-body -sS -H "Authorization: Bearer $token" "$BASE_URL/chatbots/$CHATBOT_ID/configuration")
  printf '%s' "$detail" | jq -e --arg id "$first_id" --arg tool "$TOOL_ID" '.id == $id and any(.tools[]; .toolId == $tool and .active == false)' >/dev/null
  expect_status 204 '' -X DELETE -H "Authorization: Bearer $token" "$collection/$first_id/tools/$assignment_id"
  curl --fail-with-body -sS -H "Authorization: Bearer $token" "$collection/$first_id" | jq -e '.tools == []' >/dev/null
  expect_status 409 ACTIVE_CONFIGURATION_DELETE_FORBIDDEN -X DELETE -H "Authorization: Bearer $token" "$collection/$first_id"
  curl --fail-with-body -sS -X PUT -H "Authorization: Bearer $token" "$collection/$second_id/activation" | jq -e --arg id "$second_id" '.id == $id and .active == true' >/dev/null
  curl --fail-with-body -sS -H "Authorization: Bearer $token" "$collection" | jq -e --arg a "$first_id" --arg b "$second_id" 'any(.[]; .id == $a and .active == false) and any(.[]; .id == $b and .active == true)' >/dev/null
  expect_status 204 '' -X DELETE -H "Authorization: Bearer $token" "$collection/$first_id"
  LAST_ACTIVE_ID="$second_id"
}
```

Each administrator runs their own invocation independently and records pass/fail; both must complete every check. The second invocation leaves its own second configuration active for the following checks.

```sh
run_admin_exercise "$WRITER_ONE_TOKEN"
run_admin_exercise "$WRITER_TWO_TOKEN"
```

### Repeated lookups and failure checks

All ten reader requests must return the active ID and the expected chatbot, model, prompt, temperature, version and empty tool list:

```sh
for i in {1..10}; do
  curl --fail-with-body -sS -H "Authorization: Bearer $READER_TOKEN" "$BASE_URL/chatbots/$CHATBOT_ID/configuration" |
    jq -e --arg id "$LAST_ACTIVE_ID" --arg bot "$CHATBOT_ID" --arg model "$MODEL_ID" --arg name "$EXPECTED_MODEL_NAME" '.id == $id and .chatbotId == $bot and .model.id == $model and .model.modelName == $name and .prompt == "Answer clearly." and .temperature == 0.2 and .version == "1" and .active == true and .tools == []' >/dev/null
done
```

Verify missing chatbot, no active selection, denied access and authorization-before-validation. Snapshot the active configuration before invalid or unauthorized writes and compare afterward; no protected content may appear in 401/403 responses.

```sh
collection="$BASE_URL/chatbots/$CHATBOT_ID/configurations"
before=$(curl --fail-with-body -sS -H "Authorization: Bearer $READER_TOKEN" "$BASE_URL/chatbots/$CHATBOT_ID/configuration" | jq -cS .)
before_list=$(curl --fail-with-body -sS -H "Authorization: Bearer $READER_TOKEN" "$collection" | jq -cS .)
expect_status 404 CHATBOT_NOT_FOUND -H "Authorization: Bearer $READER_TOKEN" "$BASE_URL/chatbots/$UNKNOWN_CHATBOT_ID/configuration"
expect_status 404 ACTIVE_CONFIGURATION_NOT_FOUND -H "Authorization: Bearer $READER_TOKEN" "$BASE_URL/chatbots/$EMPTY_CHATBOT_ID/configuration"
expect_status 401 '' "$BASE_URL/chatbots/$CHATBOT_ID/configuration"
expect_status 401 '' -H 'Content-Type: application/json' -d '{' "$BASE_URL/chatbots/not-a-uuid/configurations"
expect_status 401 '' -H 'Authorization: Bearer invalid' -H 'Content-Type: application/json' -d '{' "$BASE_URL/chatbots/not-a-uuid/configurations"
expect_status 403 '' -H "Authorization: Bearer $READER_TOKEN" -H 'Content-Type: application/json' -d '{' "$BASE_URL/chatbots/not-a-uuid/configurations"
valid_payload=$(jq -n --arg model "$MODEL_ID" '{modelId:$model,prompt:"Unauthorized.",temperature:0.2,version:"1"}')
expect_status 403 '' -H "Authorization: Bearer $READER_TOKEN" -H 'Content-Type: application/json' -d "$valid_payload" "$collection"
expect_status 400 INVALID_INPUT -H "Authorization: Bearer $WRITER_ONE_TOKEN" -H 'Content-Type: application/json' -d '{' "$collection"
bad_model=$(jq -n --arg model "$MISSING_MODEL_ID" '{modelId:$model,prompt:"Invalid.",temperature:0.2,version:"1"}')
expect_status 400 INVALID_INPUT -X PUT -H "Authorization: Bearer $WRITER_ONE_TOKEN" -H 'Content-Type: application/json' -d "$bad_model" "$collection/$LAST_ACTIVE_ID"
after=$(curl --fail-with-body -sS -H "Authorization: Bearer $READER_TOKEN" "$BASE_URL/chatbots/$CHATBOT_ID/configuration" | jq -cS .)
after_list=$(curl --fail-with-body -sS -H "Authorization: Bearer $READER_TOKEN" "$collection" | jq -cS .)
test "$before" = "$after"
test "$before_list" = "$after_list"
```

To verify a retrieval failure without disrupting the shared environment, run the controlled failure-injection test from `admin-backend/`:

```sh
mvn -Dtest=ActiveConfigurationIntegrationTest test
```

It must assert `CONFIGURATION_RETRIEVAL_FAILED`, no partial success and no sensitive details. Record whether all ten lookups, both independent administrator exercises, the failure checks and unchanged-state checks passed; do not record credentials. Discard the disposable environment afterward: the final active configuration cannot be deleted until another configuration is activated.
