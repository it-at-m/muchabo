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

## Security

Unauthenticated chat endpoints must reside under `/public/**`. Public access must retain an
explicit anonymous context and input validation. The runtime does not implement rate limiting;
assess abuse and model-cost exposure before public exposure and provide external traffic controls
if needed.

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
