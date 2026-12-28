# MuChaBo Backend Agent Guidance

- Treat `../admin-backend/api-spec/admin-backend.yaml` as the contract for admin API usage. When
  changing code that consumes that API, check that the specification describes the intended
  contract and that the generated client matches it. See `../admin-backend/README.md` for
  specification generation and `README.md` for client generation.
- Never edit generated OpenAPI client code manually. Regenerate it from the current specification
  when generated models or client operations need to change.
- Keep the FastAPI and AG-UI interfaces separate from the admin backend's Java implementation.
- Preserve the public runtime's explicit anonymous context and input validation. Caller-supplied
  AG-UI IDs are protocol metadata, not identity or authorization. Do not log or return credentials,
  raw upstream bodies, or provider exception details.
