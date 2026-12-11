# Admin Chatbot Configuration Contract

**Status**: Design for implementation, not an existing endpoint. Controllers and DTOs in `admin-backend/` are the future OpenAPI source of truth. All paths are relative to the admin service root. UUIDs identify individual records; version labels are not identifiers. JSON uses camelCase.

## Authorization

An authenticated bearer token is required. Reads require the existing `reader` or `writer` role; writes require `writer`. Apply method authorization before looking up protected records. A missing/invalid credential returns 401 and an authenticated caller without the required role receives 403; neither response reveals configuration details. The operator must provision a suitable service identity for runtime use. Verify CSRF behavior for changing requests with the real filter chain; do not disable it globally.

## Representations

**Configuration detail**, returned by active lookup, individual lookup, create, update and activation:

```json
{
  "id": "11111111-1111-4111-8111-111111111111",
  "chatbotId": "22222222-2222-4222-8222-222222222222",
  "model": { "id": "33333333-3333-4333-8333-333333333333", "modelName": "deployment-model" },
  "prompt": "Answer questions concisely.",
  "temperature": 0.2,
  "version": "1",
  "createdAt": "2026-12-09T09:00:00Z",
  "active": true,
  "tools": [
    {
      "id": "44444444-4444-4444-8444-444444444444",
      "toolId": "55555555-5555-4555-8555-555555555555",
      "toolName": "lookup",
      "serverId": "66666666-6666-4666-8666-666666666666",
      "active": true
    }
  ]
}
```

`createdAt` is an ISO 8601 timestamp with an offset. `tools` includes inactive assignments and is an empty array if none exist; its `id` is the assignment ID. The list response is a JSON array of summary objects containing `id`, `version`, `createdAt` and `active`; order is ascending creation time then UUID. This stable presentation order does not designate an active version. The complete set is returned; no pagination is implied.

For create and update, the entire JSON request is `{ "modelId": "<uuid>", "prompt": "...", "temperature": 0.2, "version": "..." }`. All four properties are required and non-null. Prompt and version may be empty or whitespace; version is at most 20 characters. Model must exist. `temperature` is a finite JSON number representable as a Java `Double`; no additional range is imposed. Extra write properties are rejected to avoid silently ignoring attempted changes to protected state. The update is full replacement of these four writable fields only; it never changes chatbot, ID, creation time, activation or tools.

## Operations

| Method and path | Authorization | Success | Behavior |
|-----------------|---------------|---------|----------|
| `GET /chatbots/{chatbotId}/configuration` | read | 200 detail | Return the one explicitly active configuration. |
| `GET /chatbots/{chatbotId}/configurations` | read | 200 array | Return all summaries, including previous/inactive configurations; `[]` for an existing chatbot with none. |
| `GET /chatbots/{chatbotId}/configurations/{configId}` | read | 200 detail | Retrieve the identified configuration belonging to the chatbot. |
| `POST /chatbots/{chatbotId}/configurations` | write | 201 detail | Create an inactive configuration with no assignments. |
| `PUT /chatbots/{chatbotId}/configurations/{configId}` | write | 200 detail | Replace editable fields, preserving ID and creation time. |
| `PUT /chatbots/{chatbotId}/configurations/{configId}/activation` | write | 200 detail | Select this configuration atomically; no request body. Repeating is a no-op. |
| `DELETE /chatbots/{chatbotId}/configurations/{configId}` | write | 204 no body | Delete only when inactive, cascading its assignments. |
| `POST /chatbots/{chatbotId}/configurations/{configId}/tools` | write | 201 assignment | Body `{ "toolId": "<uuid>" }`; create an active assignment for an existing tool. |
| `PUT /chatbots/{chatbotId}/configurations/{configId}/tools/{assignmentId}` | write | 200 assignment | Body `{ "active": false }` or `{ "active": true }`; update only that assignment. |
| `DELETE /chatbots/{chatbotId}/configurations/{configId}/tools/{assignmentId}` | write | 204 no body | Remove the assignment only. |

The assignment response has the same fields as an entry in the detail `tools` array. Assignment update requires a present, non-null boolean; assignment creation requires a present, non-null tool UUID. Reject unknown fields. All configuration and assignment lookups are scoped to the path's parent, so a configuration from another chatbot or assignment from another configuration is not accessible through that path.

## Failure contract

For application errors, respond with a JSON object `{ "code": "...", "message": "..." }`; messages must give a safe actionable explanation without prompts, credentials, stack traces or database details. Security-filter 401/403 responses may use the existing security format rather than this object. Validate authorization before revealing record existence. Error codes are stable for these outcomes:

| HTTP status | Code | Condition and effect |
|-------------|------|----------------------|
| 400 | `INVALID_INPUT` | Malformed UUID/JSON, missing or invalid fields, invalid model reference on create/update, or unrepresentable JSON number; no change. |
| 404 | `CHATBOT_NOT_FOUND` | Chatbot does not exist. |
| 404 | `ACTIVE_CONFIGURATION_NOT_FOUND` | Chatbot exists but has no active configuration. |
| 404 | `CONFIGURATION_NOT_FOUND` | Configuration is unknown or not owned by the path chatbot. |
| 404 | `TOOL_NOT_FOUND` | Assignment target tool does not exist. |
| 404 | `ASSIGNMENT_NOT_FOUND` | Assignment is unknown or not owned by the path configuration. |
| 409 | `ACTIVE_CONFIGURATION_DELETE_FORBIDDEN` | Select a different configuration before deletion; no change. |
| 409 | `TOOL_ALREADY_ASSIGNED` | Pair already exists, including an inactive assignment; no change. |
| 500 | `CONFIGURATION_RETRIEVAL_FAILED` | Retrieval failed, including a stored non-finite temperature that cannot be represented in JSON; no partial success. |
| 500 | `INTERNAL_ERROR` | Other unexpected failures; no partial write or internal details. |

When multiple failures are possible, authenticate and authorize first, then resolve chatbot, configuration and assignment in that order, then validate the action. A nonexistent model is invalid input; a nonexistent assignment target tool uses `TOOL_NOT_FOUND`. A failed transaction must roll back. Known concurrent uniqueness violations map to `TOOL_ALREADY_ASSIGNED`; unexpected storage failures are sanitized. A committed activation is reflected by subsequent active reads; concurrent activations and deletion follow the locking protocol in [data-model.md](../data-model.md).

## Runtime coordination

The active path and `model.modelName`, `prompt`, `temperature` match the *proposed* consumer shape in [the runtime contract](../../002-minimal-agent-runtime/contracts/admin-configuration.md); extra fields are ignored by that proposed consumer. This does not claim that the runtime adapter or service authentication is implemented or agreed. An existing model name may be empty under admin domain rules, in which case the runtime proposal treats the response as unusable and falls back. Coordinate credentials, client generation and any adapter changes separately; no runtime code changes are included here.
