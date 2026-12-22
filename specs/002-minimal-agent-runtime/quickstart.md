# Quickstart and Validation: Minimal Agent Runtime

These steps validate the feature **after implementation**; the present repository does not yet contain this endpoint. Run commands from `muchabo-backend/`. The agent dependency and lockfile must first be updated together, and `uv.lock` must be present. Do not put real credentials in version control.

## Prerequisites and local settings

1. Install Python 3.14.4 and `uv` as described in `muchabo-backend/README.md`.
2. Obtain an OpenAI-compatible Chat Completions service URL, a real model name, and any required credential. The service must send a terminal finish reason on completed streams; a `length` finish reason indicates truncation and must not be reported as a successful completion. Live requests may incur cost or send conversation data to that service.
3. Add the following settings to your existing local `muchabo-backend/.env` without overwriting unrelated settings. Replace placeholders; the admin URL below intentionally points at an unavailable local service to exercise fallback. These are proposed setting names for this implementation.

   ```dotenv
   MUCHABO_MODEL_BASE_URL=https://your-model-service.example/v1
   MUCHABO_DEFAULT_MODEL=your-model-name
   MUCHABO_MODEL_API_KEY=your-secret-if-required
   MUCHABO_ADMIN_CONFIG_URL_TEMPLATE=http://127.0.0.1:9/chatbots/{chatbot_id}/configuration
   ```

   The default prompt and temperature are built in. For a model service that requires no credential, follow the implemented provider's documented credential setting. Never paste a real `.env` or credential into logs or the repository.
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

The tests must exercise successful and failing admin lookups, default notice ordering, configured model/prompt/temperature, history, rejected inputs, sanitized errors, cancellation, a controlled two-chunk stream that withholds the second chunk until the client has received the first, real loopback streaming and truncation handling as mapped in [plan.md](plan.md). A mock admin service returning the successful [proposed configuration representation](contracts/admin-configuration.md) verifies the non-fallback path. The real-provider smoke test below is separate; the module test suite must remain deterministic without model credentials. A separately provisioned pinned `@ag-ui/client` check must also verify that its custom-event subscriber receives the notice before text.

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

For successful admin lookup, use the controlled mock and temporary HTTPX adapter in the automated suite until the admin team implements and agrees the integration. The current admin OpenAPI specification has no chatbot-configuration lookup; check the specification and generated client before implementation as described in `muchabo-backend/README.md`. Once the agreed endpoint is available, regenerate the admin specification and Python client using the component READMEs, replace the temporary adapter with the generated operation in follow-up work, and verify that an existing chatbot UUID yields the returned model, prompt and temperature without a fallback event. The proposed path is not an existing endpoint; do not edit generated code manually.

## Public exposure note

The runtime is anonymous and does not implement rate limiting. Callers can submit repeated requests, potentially consuming model capacity or incurring cost. Before public exposure, assess this risk with the deployment owner and decide whether external controls—such as gateway limits, authentication or quotas—are needed. `threadId` is caller-supplied protocol metadata and is not a trustworthy caller identity. A future rate-limiting feature should define identity and enforcement behavior separately.

No frontend display is delivered in this feature; consumers must render the fallback event and errors accessibly.
