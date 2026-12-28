# Quickstart and Validation: Minimal Agent Runtime

These steps validate the implemented feature. Run commands from `muchabo-backend/`. The agent dependency and lockfile must stay updated together, and `uv.lock` must be present. Do not put real credentials in version control.

## Prerequisites and local settings

1. Install Python 3.14.4 and `uv` as described in `muchabo-backend/README.md`.
2. Obtain an OpenAI-compatible Chat Completions service URL, a real model name, and any required credential. The service must send a terminal finish reason on completed streams; a `length` finish reason indicates truncation and must not be reported as a successful completion. Live requests may incur cost or send conversation data to that service.
3. Add the following settings to your existing local `muchabo-backend/.env` without overwriting unrelated settings. Replace placeholders; the admin URL below intentionally points at an unavailable local service to exercise fallback.

   ```dotenv
   MUCHABO_MODEL_BASE_URL=https://your-model-service.example/v1
   MUCHABO_DEFAULT_MODEL=your-model-name
   MUCHABO_MODEL_API_KEY=your-secret-if-required
   MUCHABO_ADMIN_CONFIG_URL_TEMPLATE=http://127.0.0.1:9/chatbots/{chatbot_id}/configuration
   ```

   The default prompt and temperature are built in. `MUCHABO_ADMIN_CONFIG_URL_TEMPLATE` targets
   the existing active-configuration endpoint. That endpoint requires a bearer token with a
   `reader` or `writer` role; this feature has no admin-token setting, so a deployment gateway must
   inject the service identity for live selection. Admin failure, including 401/403, selects the
   shared fallback. Never paste a real `.env` or credential into logs or the repository.
4. Install exactly the locked environment:

   ```sh
   uv sync --frozen
   ```

## Automated checks

```sh
uv run --frozen ruff format --check .
uv run --frozen ruff check .
uv run --frozen ty check
uv run --frozen pytest
```

The tests must exercise successful and failing admin lookups, default notice ordering, configured model/prompt/temperature, history, rejected inputs, sanitized errors, cancellation, a controlled two-chunk stream that withholds the second chunk until the client has received the first, real loopback streaming and truncation handling as mapped in [plan.md](plan.md). A mock admin service returning the documented active-configuration representation verifies the non-fallback path. The real-provider smoke test below is separate; the module test suite must remain deterministic without model credentials. A separately provisioned pinned `@ag-ui/client` check must also verify that its custom-event subscriber receives the notice before text.

## Pinned AG-UI client check

The isolated `test/ag_ui_client_check/` package pins `@ag-ui/client` to `1.0.5`; it does not
change the frontend package. Start the backend with a controlled model service and the settings
above, then run:

```sh
cd test/ag_ui_client_check
npm ci --ignore-scripts
npm run check
```

The check uses `HttpAgent` to verify `protocolVersion`, empty default fields, multi-turn history,
fallback subscription before text, successful completion, HTTP 422 validation, and client
disconnect after the first text event. To exercise a backend `RUN_ERROR` with the official
`onRunErrorEvent` subscriber, configure the controlled provider to fail all requests and run the
isolated error check, which skips the preceding success, validation, and disconnect checks:

```sh
npm run check:run-error
```

By default, the check expects an admin lookup failure and the visible fallback. Set
`MUCHABO_EXPECT_FALLBACK=0` when testing a usable admin response instead.

The client must display the fallback custom event and handle `RUN_ERROR`; neither is automatically
rendered as an assistant message. Use a controlled service for this check to avoid sending
conversation data to an external provider or incurring model costs.

## Live fallback and streaming smoke test

Start the local backend in a terminal:

```sh
uv run --frozen uvicorn muchabo.app:app --host 127.0.0.1 --port 8080
```

In another terminal, send a request. The UUID is a chatbot UUID; it can be arbitrary for this intentional admin-unavailable test:

```sh
curl -N -X POST 'http://127.0.0.1:8080/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs' \
  -H 'Content-Type: application/json' \
  -H 'Accept: text/event-stream' \
  --data '{"threadId":"local-thread","runId":"local-run","state":{},"messages":[{"id":"m1","role":"user","content":"Say hello in one sentence."}],"tools":[],"context":[],"forwardedProps":{}}'
```

Expected: `RUN_STARTED`, a `CUSTOM` event named `configuration_fallback`, then one or more assistant text deltas and `RUN_FINISHED`. A client must display the custom event; raw `curl` only shows the wire event. If the configured model is unavailable, expect the fallback event followed by sanitized `RUN_ERROR`, not `RUN_FINISHED`. No credential or raw upstream error should appear. The complete contract is in [chat-runtime.md](contracts/chat-runtime.md).

The controlled mock and temporary HTTPX adapter exercise successful lookup behavior without an admin credential. The admin API already exposes the active-configuration endpoint in its OpenAPI spec; its generated Python client is absent from this checkout. The production endpoint requires a bearer token with a `reader` or `writer` role, which this feature does not configure. Once deployment service authentication is agreed, regenerate the Python client using the component README and replace the temporary adapter in follow-up work. Do not edit generated code manually.

## Public exposure note

The runtime is anonymous and does not implement rate limiting. This feature does not implement an
authentication flow; the public endpoint must not be exposed to the public until an authentication
flow is implemented. Before public exposure, the deployment owner must also assess abuse and
model-cost risks and decide whether external controls such as quotas are needed. `threadId` is
caller-supplied protocol metadata and is not a trustworthy caller identity. A future rate-limiting
feature should define identity and enforcement behavior separately.

No frontend display is delivered in this feature; consumers must render the fallback event and errors accessibly.
