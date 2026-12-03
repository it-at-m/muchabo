# Data Model: Create a Configured Chatbot

**Status**: Design; the admin backend defines the authoritative bot-spec DTOs and validation, exposed via OpenAPI and consumed by the runtime. Existing storage constraints alone do not establish contract validity. The constitutional package migration is present in the working tree but requires further verification.

## Existing records

| Record | Relevant fields | Relationships and rules |
|---|---|---|
| Chatbot | UUID `id`, required `name` (maximum 100 characters) | Zero or more configurations; duplicate names are permitted. Creation in this feature adds exactly one initial configuration. |
| Chatbot configuration | UUID `id`, required `prompt`, numeric `temperature`, `version` (maximum 20 characters), generated `createdAt` | Exactly one chatbot and existing model; zero or more tool assignments. Version labels are neither unique nor evidence of publication or activation. |
| Model | UUID `id`, required unique `modelName` | Existing reference; not created or modified here. |
| MCP tool | UUID `id`, required `name`, existing server, optional description | Existing reference; not created or modified here. |
| Chatbot tool assignment | UUID `id`, required `isActive` | Exactly one configuration and tool; each configuration/tool pair is unique. Omitted active state defaults to `true`; explicit `false` is retained. |

The detailed as-built attributes and deletion rules are in [the core domain specification](../001-specify-core-domain/spec.md). No storage migration is currently assumed; add a Flyway migration only if a proven requirement demands one.

## Creation and retrieval

The request carries a name and one configuration containing a model identifier, prompt, temperature, version and optional tool identifiers with optional active flags. The admin-owned bot-spec DTO defines shared wire fields and their validation; generate OpenAPI from that source, generate frontend types and consume generated models in the runtime where supported. Resolve the model and tools in the service and validate the resulting specification locally before saving. Validate required values, size limits, numeric type, references and duplicate tool IDs. Empty text and whitespace remain permitted by the current model and no temperature range is invented; any future constraint must be added to the authoritative contract and enforced consistently. A validation failure or inability to complete local validation prevents all writes. Reference existence is an admin-side persistence rule; runtime validation enforces the applicable contract rules without accessing the admin database.

The resolved specification includes the model's ID and name; prompt, numeric temperature and version; and each tool's ID, name, server ID/name/address and active flag. Secrets must never appear in the specification: reject credential-bearing server addresses safely rather than copy credentials into a response or log. This is a validated administrative representation, not proof of an available model, a published immutable version or an executable agent. The runtime consumer uses the same resolved contract and enforces rules that OpenAPI cannot express; define such rules at the admin source, preserve one fixture set and test both implementations against it. Do not hand-maintain a second schema.

Save chatbot, configuration and assignments in one transaction. Resolve existing references using ordinary Spring Data JPA lookups and validate the resolved specification; do not add explicit locks or guarantee a stable snapshot under concurrent changes. Database foreign keys and existing cascade rules remain in effect, including deletion of assignments when a tool or its server is deleted. A failed transaction leaves no new records. Generate identifiers and creation time using existing facilities. Do not modify the referenced records. Use MapStruct-generated DTO/domain mappings where supported; keep validation and reference resolution separate.

The existing model does not identify an initial, active or latest configuration. A retrieval returns the chatbot and its configurations without selecting one by version, timestamp or ordering; the initial configuration is identified by its returned UUID. A chatbot predating this feature may have zero or multiple configurations.

## Lifecycle and boundaries

Creation records a configuration but does not publish, activate, execute or change it. No publication state transition, secret storage, model/tool management or new deletion behavior is included. Any later publishing feature must enforce immutable published versions and evaluation gates.
