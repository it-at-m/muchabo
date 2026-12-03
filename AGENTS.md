# Agent Guidance

Follow `.specify/memory/constitution.md` and the affected component's README and configuration.
Run commands from the component directory unless stated otherwise. Before committing, pass the
formatter and static analysis checks for every affected component; before opening a pull request,
pass its applicable tests and quality checks.

## Containers

- Use Podman for container builds and execution.

## Java — `admin-backend/`

- Use Maven and the Java version configured in `pom.xml`.
- Use Spotless for formatting, PMD for static analysis, and SpotBugs with Find Security Bugs
  for bytecode analysis. `mvn clean verify` runs the configured checks and tests.
- To check formatting separately, run `mvn spotless:check`. To apply formatting when needed,
  run `mvn spotless:apply` and review the changes.
- Use the project's Maven test configuration for tests; `mvn test` runs the unit test phase.

## Python — `muchabo-backend/`

- Use `uv` for the Python environment, dependencies, and commands. The module requires frozen
  execution and installation, which need a lockfile; report the blocker if it is missing.
- Use Ruff for formatting and linting, ty for type checking, and pytest for tests:
  - `uv run --frozen ruff format --check .`
  - `uv run --frozen ruff check .`
  - `uv run --frozen ty check`
  - `uv run --frozen pytest`
- When formatting changes are needed, use `uv run --frozen ruff format .` and review the changes.

## JavaScript and TypeScript

- Use Node.js and npm with each package's `package.json` and lockfile. Follow the Node.js
  version declared by the affected package.
- In `admin-frontend/` and `webcomponent/`, use `npm run lint` for Prettier, ESLint, and
  `vue-tsc` checks, and `npm run test` for Vitest. The lint script also generates the API client.
- `webcomponent/` is planned to become `muchabo-frontend/`; until that migration, follow each
  directory's current configuration and do not assume the migration has already occurred.
- In `muchabo-frontend/`, use `npm run lint` for Prettier and `vue-tsc` checks, and
  `npm run test` for Vitest. ESLint is not currently configured in this package.
- In `docs/`, use `npm run lint` for Prettier and Markdownlint.
- Where a package defines `npm run fix`, use it only when formatting or lint fixes are needed,
  and review the resulting changes.
