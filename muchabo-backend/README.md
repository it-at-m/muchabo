# MuChaBo Backend

## Technology Stack

- Python 3.14.4 (pinned in `.python-version`) and uv; the package requires Python 3.14 or later
- FastAPI, Uvicorn, Pydantic, Pydantic Settings, and HTTPX
- Ruff and ty for code quality and type checking
- pytest, pytest-asyncio, and pytest-cov for testing and coverage

The selected agent framework is Pydantic AI, and the selected tracing platform is Langfuse.

## Interfaces

The bot configuration data model is defined by `admin-backend/`.
AG-UI is the chosen communication protocol with `muchabo-frontend/`.

## Security

Unauthenticated chat endpoints must reside under `/public/**`. Public access must retain an
explicit anonymous context, input validation, and rate limits.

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
