# MuChaBo Backend

The MuChaBo backend provides the FastAPI chat runtime. It communicates with
`muchabo-frontend/` using AG-UI and reads chatbot configuration through the admin backend's HTTP
API; it does not depend on the admin backend's Java implementation.

## Technology Stack

- Python 3.14.4 (pinned in `.python-version`), managed with uv; the package requires Python 3.14
  or later
- FastAPI, Uvicorn, Pydantic, Pydantic Settings, HTTPX, and Pydantic AI
- Ruff and ty for code quality and type checking
- pytest, pytest-asyncio, and pytest-cov for testing and coverage
- Langfuse as tracing platform

## Local Development

Generate the admin API client as described below, then install the locked dependencies and start
the backend from this directory:

```sh
uv sync --frozen
uv run --frozen uvicorn muchabo.app:app --host 127.0.0.1 --port 8080
```

Frozen uv commands require `uv.lock`. The generated admin client is ignored by Git, so a fresh
checkout needs the client generated before dependency installation.

## Admin API and Generated Client

The admin backend's OpenAPI specification in `../admin-backend/api-spec/` defines the HTTP API
and data models consumed here. See [`../admin-backend/README.md`](../admin-backend/README.md) for
how that specification is generated. MuChaBo's FastAPI and AG-UI interfaces are separate.

`openapi-generator.json` configures the Python generator to create the asynchronous HTTPX client
and Pydantic models in `generated/admin-backend/`. This output is ignored by Git and is generated
with OpenAPI Generator `7.29.0` during the container image build. The runtime image contains the
client package, but not the generator or Java.

To generate the client locally, run one of these options from the repository root. Afterward,
install the backend dependencies from `muchabo-backend/` with `uv sync --frozen`.

**Pinned Podman CLI image (no local Java or generator install):**

```sh
podman run --rm -v "$PWD:/local" -w /local/muchabo-backend \
  docker.io/openapitools/openapi-generator-cli:v7.29.0 generate -c openapi-generator.json
```

**Alternative: install the pinned CLI with uv.** This option requires a compatible Java runtime
on `PATH`:

```sh
cd muchabo-backend
uv tool install --python 3.14 openapi-generator-cli==7.29.0
openapi-generator-cli generate -c openapi-generator.json
```

If a registry mirror does not carry the generator image, build the Dockerfile's generator stage
instead. Pass the proxy build arguments described under [Container Deployment](#container-deployment)
if required by your build environment, then copy its generated output into the checkout:

```sh
podman build -f muchabo-backend/Dockerfile --target admin-client-generator \
  -t muchabo-backend-generator .
container=$(podman create muchabo-backend-generator true)
podman cp "$container":/workspace/muchabo-backend/generated muchabo-backend/
podman rm "$container"
```

## Public Chat Runtime

`POST /public/chatbots/{chatbot_id}/runs` accepts the supported text-only AG-UI request format
without authentication. The chatbot UUID identifies the chatbot; callers cannot select its model,
prompt, service URL, admin URL, or credentials. Only user and assistant history included in the
request is sent to the model. This release does not persist conversations, run tools, or provide a
conversation checkpointer.

Missing or malformed chatbot UUIDs and invalid request bodies receive an actionable HTTP 422 before
the runtime contacts the admin or model service.

Configure the OpenAI-compatible model service with operator-owned environment settings:

```dotenv
MUCHABO_MODEL_BASE_URL=https://your-model-service.example/v1
MUCHABO_DEFAULT_MODEL=your-model-name
MUCHABO_MODEL_API_KEY=your-secret-if-required
MUCHABO_ADMIN_BASE_URL=http://127.0.0.1:8086
```

The model API key is optional for services that do not require one. The provider must return a
terminal finish reason; a missing finish reason or `length` truncation is reported as a failed run.
When an admin lookup is unavailable or returns an invalid response, the runtime uses the fixed
default prompt and temperature and emits a `configuration_fallback` custom event before text.
Admin 401/403 responses use the same fallback; this does not expose or authorize the denied
configuration. AG-UI clients do not automatically display this custom event: consumers must
subscribe to it and render its message, and display actionable `RUN_ERROR` messages accessibly.

The admin backend documents and implements `GET /chatbots/{chatbotId}/configuration`. The runtime
configures only the admin service base URL; the generated Python client supplies the operation path
and validates its response. Tool metadata is ignored. The operation requires an authorized bearer
token (`reader` or `writer`). The runtime does not configure admin credentials, so a deployment
gateway must inject the service identity for active configuration selection; otherwise 401/403
intentionally trigger the visible fallback.

### AG-UI Client Compatibility Check

The isolated `test/ag_ui_client_check/` package pins the official `@ag-ui/client` to `1.0.5`.
Start the backend with a controlled model service, then run from this directory:

```sh
cd test/ag_ui_client_check
npm ci --ignore-scripts
npm run check
```

The check covers protocol defaults, multi-turn history, the fallback event before text, successful
completion, HTTP 422 validation, and disconnect during streaming. It expects admin fallback by
default; set `MUCHABO_EXPECT_FALLBACK=0` when testing a usable admin response. To check the
client's `onRunErrorEvent`, configure the controlled provider to fail all requests and run:

```sh
npm run check:run-error
```

Use a controlled model service for these checks to avoid sending conversation data to an external
provider or incurring model costs.

## Public Chat Runtime

`POST /public/chatbots/{chatbot_id}/runs` accepts the supported text-only AG-UI request format
without authentication. The chatbot UUID identifies the chatbot; callers cannot select its model,
prompt, service URL, admin URL, or credentials. Only user and assistant history included in the
request is sent to the model. This release does not persist conversations, run tools, or provide a
conversation checkpointer.

Configure the OpenAI-compatible model service with operator-owned environment settings:

```dotenv
MUCHABO_MODEL_BASE_URL=https://your-model-service.example/v1
MUCHABO_DEFAULT_MODEL=your-model-name
MUCHABO_MODEL_API_KEY=your-secret-if-required
MUCHABO_ADMIN_BASE_URL=http://127.0.0.1:8086
```

The model API key is optional for services that do not require one. The provider must return a
terminal finish reason; a missing finish reason or `length` truncation is reported as a failed run.
When an admin lookup is unavailable or returns an invalid response, the runtime uses the fixed
default prompt and temperature and emits a `configuration_fallback` custom event before text.
Admin 401/403 responses use the same fallback; this does not expose or authorize the denied
configuration. AG-UI clients do not automatically display this custom event: consumers must
subscribe to it and render its message, and display actionable `RUN_ERROR` messages accessibly.

The admin backend documents and implements `GET /chatbots/{chatbotId}/configuration`. The runtime
configures only the admin service base URL; the generated Python client supplies the operation path
and validates its response. Tool metadata is ignored. The operation requires an authorized bearer
token (`reader` or `writer`). The runtime does not configure admin credentials, so a deployment
gateway must inject the service identity for active configuration selection; otherwise 401/403
intentionally trigger the visible fallback.

### AG-UI Client Compatibility Check

The isolated `test/ag_ui_client_check/` package pins the official `@ag-ui/client` to `1.0.5`.
Start the backend with a controlled model service, then run from this directory:

```sh
cd test/ag_ui_client_check
npm ci --ignore-scripts
npm run check
```

The check covers protocol defaults, multi-turn history, the fallback event before text, successful
completion, HTTP 422 validation, and disconnect during streaming. It expects admin fallback by
default; set `MUCHABO_EXPECT_FALLBACK=0` when testing a usable admin response. To check the
client's `onRunErrorEvent`, configure the controlled provider to fail all requests and run:

```sh
npm run check:run-error
```

Use a controlled model service for these checks to avoid sending conversation data to an external
provider or incurring model costs.

## Security

The public chat endpoint is anonymous and the runtime does not implement authentication, rate
limiting, or other abuse/model-cost controls. Before public exposure, operators should assess
abuse and model-cost risks and decide which external controls the deployment requires. Any future
authentication flow belongs to a separately scoped feature or deployment layer; this runtime
remains anonymous. Caller-supplied AG-UI IDs are not identity or authorization.

## Container Deployment

Build from the repository root so the image build can generate the Python client from the admin
OpenAPI specification. Generated source is not taken from the host checkout and is not generated
when the container starts. The runtime image installs locked production dependencies in a Red Hat
UBI minimal image and runs `main.py` as a non-root user:

```sh
podman build -f muchabo-backend/Dockerfile -t muchabo-backend .
```

When a build environment needs a proxy to download the generator's Python interpreter and package,
pass the standard proxy variables as build args. The generator stage uses them for its uv downloads;
empty args permit direct access on unrestricted runners:

```sh
podman build \
  --build-arg "http_proxy=$http_proxy" \
  --build-arg "https_proxy=$https_proxy" \
  --build-arg "no_proxy=$no_proxy" \
  -f muchabo-backend/Dockerfile -t muchabo-backend .
```

The build requires `uv.lock`. The application listens on container port `8080`; provide runtime
settings through environment variables. The repository's `compose.yaml` builds this image, loads
the root `.env` file, and maps host port `8080` to container port `8080`.
