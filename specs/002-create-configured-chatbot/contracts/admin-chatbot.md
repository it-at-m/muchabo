# Administrative Chatbot Contract

**Status: implemented in the working tree; full quality and consumer/provider verification remains open.** Admin backend DTOs and their validation are the authoritative bot-spec contract; Springdoc exposes it through OpenAPI, from which the admin frontend client/types and runtime models are generated. This describes draft administration, not a published runtime API or activation. Mapping this draft to a Pydantic AI agent has not been demonstrated.

## Access and common behavior

Authenticated admin readers or writers may retrieve; only admin writers may create, matching the existing example role convention. Equivalent least-privilege authorities apply for the permissions profile. Method-level authorization and the project's gateway, CSRF and security configuration apply. Do not expose data to unauthorized callers or log request bodies, prompts or secrets. Errors use safe Spring problem details without raw rejected values or internal exception details.

## `POST /chatbots`

Request: chatbot `name` and one `configuration` with `modelId`, `prompt`, numeric `temperature`, `version`, and optional `tools`, an array of `{toolId, active?}`. Omitting the array means no assignments; omitting `active` means true, while explicit `false` stays false. Explicit null for `tools` or `active` is rejected rather than treated as omission; temperature must be a JSON number, not a string coerced into one. Verify the chosen deserialization distinguishes omission from explicit null. Preserve decoded submitted string values exactly, including decomposed Unicode and escaped JSON, despite the existing normalization filter. A tool may occur at most once. The admin-owned DTO and shared validation rules are described in [data-model.md](../data-model.md); reference existence and assignment uniqueness are additionally enforced by the admin service.

For example, `{"name":"Example","configuration":{"modelId":"00000000-0000-4000-8000-000000000001","prompt":"Answer questions","temperature":0.7,"version":"v1"}}` creates a draft if the referenced model exists. Name is required and at most 100 characters; prompt, numeric temperature and version are required, and version is at most 20 characters. Empty and whitespace strings are permitted and no temperature range is imposed.

On success return **201** and the chatbot identifier, name and one configuration in the response representation below. Exactly one chatbot and configuration and the requested assignments must be committed together. Duplicate chatbot names are permitted.

## `GET /chatbots/{chatbotId}`

Return **200** for an existing chatbot with `id`, `name`, and `configurations`. Each configuration contains `id`, `modelId`, `modelName`, `prompt`, `temperature`, `version`, `createdAt` (offset-aware timestamp), and `tools`, each containing `toolId`, tool `name`, `serverId`, `serverName`, `serverUrl` and `active`. The creation result has the same representation with exactly one configuration. The configuration fields form the resolved admin-owned specification consumed by the runtime contract model; no consumer reads the admin database. Retrieval includes all configurations rather than arbitrarily selecting a version or an initial record; ordering is unspecified. The client can identify the created initial configuration by its returned ID.

## Error outcomes

| Condition | Status | Outcome |
|---|---:|---|
| Malformed input, invalid admin-defined specification, credential-bearing server address, missing model/tool, repeated tool | 400 | Safe explanation identifying the field or reference without echoing credentials; nothing committed. |
| No authenticated principal | 401 or 403 | Denied without data disclosed or created; verify actual authentication/CSRF filter order. |
| Insufficient role or invalid CSRF protection | 403 | No data disclosed or created. |
| Unknown chatbot on retrieval | 404 | Safe not-found response. |
| Local validation cannot complete | 500 | Safe generic validation failure; nothing committed. |
| Unexpected persistence failure, including a database locking failure | 500 | Safe generic response; nothing committed. No special concurrent-reference ordering or stable-snapshot guarantee is provided. |

Creation does not call an external validator: the admin validates the authoritative DTO locally. Runtime contract validation consumes the admin-owned schema and enforces its non-OpenAPI constraints, with parity tests on both sides. Admin clients adopt the generated contract; no existing endpoint is removed. A later runtime-facing API must add authenticated access to immutable published versions, request-time selection and a coordinated consumer migration. These draft routes neither publish nor establish such an API.
