# Development Standards

These project-wide operational conventions support the MuChaBo constitution at
`.specify/memory/constitution.md`. Changes require a reviewed pull request and must preserve
constitutional principles. Component-level guidance belongs in each component's README.

## Local Ports

Default local ports are conventions; the deployed configuration is authoritative.

| Service         | Port |
| --------------- | ---- |
| RefArch gateway | 8083 |
| Keycloak        | 8100 |
| PostgreSQL      | 5432 |

External traffic must enter through the gateway.

## Spec Kit Guidance Maintenance

Project templates in `.specify/templates/` and the local task command in
`.opencode/commands/speckit.tasks.md` include constitution-specific verification rules.
After a Spec Kit integration refresh or upgrade, review their diff and preserve those rules.
Do not hand-edit preset- or extension-owned command layers; customize them through the
Spec Kit resolution stack instead.
