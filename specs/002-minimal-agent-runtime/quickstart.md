# Quickstart and Validation: Minimal Agent Runtime

These steps validate the feature **after implementation**; the present repository does not yet contain this endpoint. Run commands from `muchabo-backend/`. The agent dependency and lockfile must first be updated together, and `uv.lock` must be present. Do not put real credentials in version control.

## Prerequisites and local settings

1. Install Python 3.14.4 and `uv` as described in `muchabo-backend/README.md`.
2. Obtain an OpenAI-compatible Chat Completions service URL, a real model name, and any required credential. The service must send a terminal finish reason on completed streams. Live requests may incur cost or send conversation data to that service.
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

The tests must exercise successful and failing admin lookups, default notice ordering, configured model/prompt/temperature, history, rejected inputs, rolling rate-limit boundaries and concurrency, sanitized errors, cancellation, real loopback streaming and telemetry privacy/failure behavior as mapped in [plan.md](plan.md). A mock admin service returning the successful [proposed configuration representation](contracts/admin-configuration.md) verifies the non-fallback path. The real-provider smoke test below is separate; the module test suite must remain deterministic without model or Langfuse credentials. A separately provisioned pinned `@ag-ui/client` check must also verify that its custom-event subscriber receives the notice before text.

## Live fallback and streaming smoke test

Start one local worker in a terminal:

```sh
uv run --frozen uvicorn muchabo.app:app --host 127.0.0.1 --port 8080 --workers 1
```

In another terminal, send a request. The UUID is a chatbot UUID; it can be arbitrary for this intentional admin-unavailable test:

```sh
curl -N -X POST 'http://127.0.0.1:8080/public/chatbots/123e4567-e89b-12d3-a456-426614174000/runs' \
  -H 'Content-Type: application/json' \
  -H 'Accept: text/event-stream' \
  --data '{"threadId":"local-thread","runId":"local-run","state":{},"messages":[{"id":"m1","role":"user","content":"Say hello in one sentence."}],"tools":[],"context":[],"forwardedProps":{}}'
```

Expected: `RUN_STARTED`, a `CUSTOM` event named `configuration_fallback`, then one or more assistant text deltas and `RUN_FINISHED`. A client must display the custom event; raw `curl` only shows the wire event. If the configured model is unavailable, expect the fallback event followed by sanitized `RUN_ERROR`, not `RUN_FINISHED`. No credential or raw upstream error should appear. The complete contract is in [chat-runtime.md](contracts/chat-runtime.md).

For successful admin lookup, use the controlled mock in the automated suite until the admin team implements and agrees the integration. Once available, configure its approved URL template and service authentication, repeat the request with an existing chatbot UUID, and verify that the returned model, prompt and temperature are used without a fallback event. The proposed path is not an existing endpoint.

## Langfuse smoke test

Tracing is always attempted. To test it after implementation, obtain an approved Langfuse project; self-hosted deployments must be version 4.59.0 or newer. Add the following to the existing local `.env`, replacing placeholders without sharing the values:

```dotenv
LANGFUSE_BASE_URL=https://your-approved-langfuse.example
LANGFUSE_PUBLIC_KEY=your-langfuse-public-key
LANGFUSE_SECRET_KEY=your-langfuse-secret-key
```

Restart the runtime and repeat the sample request twice with the same `threadId` and distinct `runId` values, using synthetic data. After background export, inspect the project's Langfuse traces: both runs should appear in one session; each run and model operation should be linked, the configuration source should be `default`, and timing, outcome, model and available usage should be visible. Prompts, response text, raw caller identifiers and credentials must not appear. A lack of a trace may indicate configuration or export failure; it must not change the chat result. See [tracing.md](contracts/tracing.md) for privacy, failure and retention requirements.

## Deployment boundary

The in-process rolling rate limiter is valid only for one worker and one replica, and restarts reset it. Multi-worker, multi-replica or restart-continuous enforcement requires a trusted shared gateway or another shared mechanism before deployment. Configure only trusted proxy addresses, strip untrusted forwarding headers at the proxy, prevent direct bypass and verify the reported client address. No frontend display is delivered in this feature; consumers must render the fallback event and errors accessibly.
