# muchabo backend

FastAPI service scaffolded with uv.

## Start

```bash
uv sync --frozen
uv run --frozen python main.py
```

## Admin contract models

The runtime contract models are generated from `admin-backend/api-spec/admin-backend.yaml`.
After updating the admin OpenAPI, regenerate them from `admin-frontend/`:

```bash
npm ci
npm run generate-runtime-contract
```

Then normalize the generated files with the locked runtime tools from `muchabo-backend/`:

```bash
uv sync --frozen
uv run --frozen ruff check --fix muchabo_contract
uv run --frozen ruff format muchabo_contract
```

The generator imports Pydantic, Pydantic Core and typing extensions directly, so those
dependencies are pinned alongside the rest of the runtime dependencies.
