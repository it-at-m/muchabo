# MuChaBo Backend

## Technology Stack

- Python 3.14.4 (pinned in `.python-version`) and uv; the package requires Python 3.14 or later
- FastAPI, Uvicorn, Pydantic, Pydantic Settings, and HTTPX
- Ruff and ty for code quality and type checking
- pytest, pytest-asyncio, and pytest-cov for testing and coverage

The selected agent framework is Pydantic AI, and the selected tracing platform is Langfuse.

## Interfaces

The admin backend's OpenAPI specification in `../admin-backend/api-spec/` is the contract for
the admin API and its data models. Before changing code, check that the specification is current
and that the generated Python client and models match it; regenerate the specification and client
if needed. See `../admin-backend/README.md` for specification generation. OpenAPI generated code
must not be edited manually. MuChaBo's FastAPI and AG-UI interfaces remain separate.

Install OpenAPI Generator CLI as a uv tool. The generator also requires Java on `PATH`:

```sh
uv tool install 'openapi-generator-cli'
```

`openapi-generator.json` configures the `python` generator, the admin specification, and the
output directory `generated/admin-backend/`. It selects the asynchronous HTTPX client and
Pydantic models. To generate the client, run from this directory:

```sh
openapi-generator-cli generate -c openapi-generator.json
```


AG-UI is the chosen communication protocol with `muchabo-frontend/`.

## Public chat runtime

`POST /public/chatbots/{chatbot_id}/runs` accepts the supported text-only AG-UI request format
without authentication. The chatbot UUID identifies the chatbot; callers cannot select its model,
prompt, service URL, admin URL, or credentials. Only request-supplied user/assistant history is
sent to the model. This release does not persist conversations, run tools, or provide a
conversation checkpointer.

Configure the OpenAI-compatible model service with operator-owned environment settings:

```dotenv
MUCHABO_MODEL_BASE_URL=https://your-model-service.example/v1
MUCHABO_DEFAULT_MODEL=your-model-name
MUCHABO_MODEL_API_KEY=your-secret-if-required
MUCHABO_ADMIN_CONFIG_URL_TEMPLATE=http://127.0.0.1:8086/chatbots/{chatbot_id}/configuration
```

The model API key is optional for services that do not require one. The provider must return a
terminal finish reason; a missing finish reason or `length` truncation is reported as a failed run.
When admin lookup is unavailable or returns an invalid response, the runtime uses the fixed
default prompt and temperature and emits a `configuration_fallback` custom event before text.
Admin 401/403 responses use the same fallback; this does not expose or authorize the denied
configuration. The event is not automatically displayed by AG-UI clients: consumers must
subscribe to it and render its message, and display actionable `RUN_ERROR` messages accessibly.

The admin backend already documents and implements `GET /chatbots/{chatbotId}/configuration`; the
active response contains the consumed model, prompt, and temperature fields plus ignored tool
metadata. That endpoint requires an authorized bearer token (`reader` or `writer`). This runtime
does not configure admin credentials, so a deployment gateway must inject the service identity
for active configuration selection; otherwise 401/403 intentionally trigger the visible fallback.
The generated Python admin client is absent from this checkout. Generating and adopting it is
follow-up work after runtime service authentication is agreed; the current runtime uses its small
HTTPX adapter and never accesses admin Java classes or data directly.

See [`../specs/002-minimal-agent-runtime/quickstart.md`](../specs/002-minimal-agent-runtime/quickstart.md)
for local validation and the separately provisioned AG-UI client check.

After starting the backend with a controlled model service, run the pinned official-client check
from this directory:

```sh
cd test/ag_ui_client_check
npm ci --ignore-scripts
npm run check
```

The check expects admin fallback by default; set `MUCHABO_EXPECT_FALLBACK=0` for a successful
admin lookup. To verify the client's `onRunErrorEvent` when the controlled provider fails all
requests, run `npm run check:run-error` as described in the quickstart.

## Security

Unauthenticated chat endpoints must reside under `/public/**`. Public access must retain an
explicit anonymous context and input validation. The runtime does not implement authentication,
rate limiting, or other abuse/model-cost controls. Do not expose the endpoint to the public until
an authentication flow is implemented. Before public exposure, the deployment owner must also
assess abuse and model-cost risks and decide whether other external controls are needed. Do not
treat caller-supplied AG-UI IDs as identity or authorization, and never log or return credentials,
raw upstream bodies, or provider exception details.

## Python Commands

Use `uv run --frozen` for project execution and `uv sync --frozen` for dependency installation.
These commands require the module's lockfile.

## Container Deployment

The Dockerfile installs locked production dependencies with uv in a Red Hat UBI minimal image
and runs `main.py` as a non-root user. From this directory, build the image with:

```sh
docker build -t muchabo-backend .
```

The build requires `uv.lock`. The application listens on container port `8080`; provide runtime
settings through environment variables. The repository's `compose.yaml` builds this image,
loads the root `.env` file, and maps host port `8080` to container port `8080`.
