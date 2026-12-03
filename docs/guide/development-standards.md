# Development Standards

These operational and component-level conventions support the MuChaBo constitution at
`.specify/memory/constitution.md`. Changes require a reviewed
pull request and must preserve constitutional principles and fixed technology decisions.
Keep this guidance consistent with the affected component's README and configuration.

## Local Ports

Default local ports are conventions; the deployed configuration is authoritative.

| Service         | Port |
| --------------- | ---- |
| RefArch gateway | 8083 |
| Admin frontend  | 8081 |
| Chat frontend   | 8082 |
| Admin backend   | 8086 |
| Keycloak        | 8100 |
| PostgreSQL      | 5432 |

External traffic must enter through the gateway, as required by the constitution.

## RefArch Security

- The Spring Boot admin backend must enforce method-level role-based access with
  `@PreAuthorize`.
- Unauthenticated chat endpoints must reside under `/public/**`, or use
  `refarch.security.public-patterns` where applicable. Public access must retain the explicit
  anonymous context, input validation, and rate limits required by the constitution.
- Spring Boot RefArch CSRF exceptions must use `refarch.security.csrf-whitelisted` and
  document why the exception is appropriate.
- The admin backend's `no-security` profile is for isolated development only. It requires the
  `local` or `test` profile, binds to `127.0.0.1`, and supplies a local writer identity while
  retaining method authorization and CSRF protection. It cannot be combined with the
  `keycloak-permissions` profile and must not be used to verify production authorization.

## Frontend Conventions

- Vue components must use the Composition API with `<script setup lang="ts">`.
- Translations must use ISO-639-1 JSON files in `locales/`, with German (`de`) as the default.
- The admin frontend must use Vuetify Vite Plugin auto-imports. Manual Vuetify component imports
  in `<script>` are forbidden.

## Administrative Chatbot Contract

- The admin backend owns the draft bot specification, validates it locally and publishes it
  through `admin-backend/api-spec/admin-backend.yaml`. Generate the TypeScript client with
  `npm run pre-build` and the runtime contract models with `npm run generate-runtime-contract`
  in `admin-frontend/`; see `muchabo-backend/README.md` for Python normalization.
- `POST /chatbots` creates a chatbot and one configuration atomically; `GET /chatbots/{id}`
  returns all configurations. A version label is not a published or active version. Future
  activation requires an immutable published version and successful bot evaluations.
- The generated runtime contract consumer validates the draft, but mapping the specification
  to a Pydantic AI agent is not yet demonstrated. Consumer compatibility must be checked against
  the shared fixtures and the generated-client/provider suite, not inferred from generation.
- See `specs/002-create-configured-chatbot/contracts/admin-chatbot.md` for field rules and safe
  errors and its `quickstart.md` for isolated local setup and verification.

## Verification and Migrations

- Run `mvn clean verify` in `admin-backend/` for Maven verification, including Spotless,
  PMD, SpotBugs, and the findsecbugs plugin.
- Both `admin-frontend/` and `muchabo-frontend/` must run their configured ESLint, Prettier,
  and `vue-tsc` checks, plus `npm run test` for Vitest.
- Admin schema changes must use versioned Flyway SQL migrations. Use `mvn flyway:migrate`
  with the appropriate database configuration for explicit migration execution.
- Python project execution must use `uv run --frozen`, and dependency installation must use
  `uv sync --frozen`, as required by the constitution.

## Spec Kit Guidance Maintenance

Project templates in `.specify/templates/` and the local task command in
`.opencode/commands/speckit.tasks.md` include constitution-specific verification rules.
After a Spec Kit integration refresh or upgrade, review their diff and preserve those rules.
Do not hand-edit preset- or extension-owned command layers; customize them through the
Spec Kit resolution stack instead.

## Amendment Migration Notes

Constitution v3.0.0 replaces literal line-count minimisation and blanket wrapper prohibition
with justified, maintainable simplicity; clarifies accepted traceability sources; and replaces
the zero-vulnerability absolute with severity-based, documented risk treatment.

Review active plans and generated task lists for the updated traceability, Complexity Tracking,
and mandatory verification rules before implementation. For features involving approvals,
include immutable spec versions, exact pending-action arguments, current permission checks,
and trusted minimum approval policy in their contracts and verification. Review supply-chain
gates and suppressions against the revised policy before merge or release.

Operational conventions moved here retain their existing intent. The original ratification date,
2026-11-17, is restored from the v1.0.0 constitution in commit `9b53b27`.
