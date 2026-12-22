# Admin Configuration Consumer Contract

**Status: the admin operation is implemented and documented; runtime service authentication is not configured by this feature.** The current admin OpenAPI specification and `ChatbotConfigController` expose `GET /chatbots/{chatbotId}/configuration` and return the fields below. The operation requires a bearer token with a `reader` or `writer` role. This runtime has no admin-token setting: without a credential-injecting deployment gateway, the lookup will receive 401/403 and use fallback. The runtime must not import admin Java classes or access its database.

The operation is present in the admin OpenAPI specification, but `muchabo-backend/generated/admin-backend/` is absent from this checkout. This feature keeps a temporary HTTPX adapter because it does not define admin credentials; admin authentication and generated-client integration are follow-up work. Regenerate the Python client from the documented workflow after that integration is agreed. Never edit generated code manually. Until an authorized lookup is available, failed live lookups use the documented fallback.

## Lookup

Make one REST GET per valid run to an operator-configured URL template containing the chatbot UUID. The active local operation is:

```text
http://127.0.0.1:8086/chatbots/{chatbot_id}/configuration
```

`chatbot_id` denotes the chatbot, not a configuration ID. The admin service alone selects and returns its active configuration; the runtime does not sort by creation time or version. The documented `ChatbotConfigResponseDTO` has this representation (additional identity, timestamp, active and tool fields are ignored):

```json
{
  "model": { "modelName": "deployment-model" },
  "prompt": "Answer questions concisely.",
  "temperature": 0.2,
  "version": "1"
}
```

The required consumed fields are `model.modelName` (non-empty string), `prompt` (string, including an empty string if admin supplies one), and `temperature` (finite JSON number; booleans are not numbers). Extra configuration fields and tool assignments are ignored; they are neither executed nor exposed. The eventual admin team may agree a different public representation; update this contract and the adapter together.

Use a bounded total lookup deadline of 2 seconds, finite connection/read timeouts, and a reused asynchronous client. The admin operation requires a bearer-token identity with `reader` or `writer`; callers never supply upstream credentials or URLs. This feature does not configure that token, so an external gateway must inject it for live admin selection. Never log or return credentials, raw admin errors or response bodies.

## Outcomes

| Outcome | Runtime behavior |
| --- | --- |
| 2xx with usable configuration | Apply returned model, prompt and temperature. |
| Timeout, network failure, any non-2xx including 401, 403 and 404, malformed JSON, or invalid/missing required fields | Use the shared default and emit the public fallback event before text. |
| Task cancellation or client disconnect | Cancel and clean up; do not convert cancellation into fallback work. |

Default prompt: `You are a helpful assistant. Answer clearly and concisely. If you do not know, say so.` Default temperature: `0.2`. The operator supplies the default model name and model service details. If they are missing or unusable, send the fallback indication then a sanitized generation failure. Fallback following admin authorization denial is an explicit product decision; it never exposes the denied configuration and does not prove the chatbot exists or the caller is authorized.
