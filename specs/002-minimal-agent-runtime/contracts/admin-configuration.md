# Proposed Admin Configuration Consumer Contract

**Status: proposed, not implemented or agreed by `admin-backend/`.** This document defines a minimal mockable boundary for the runtime. The admin team must agree the actual path, representation and service authentication before live integration; the consumer adapter may be adjusted without changing the public conversation contract. The runtime must not import admin Java classes or access its database.

The current admin OpenAPI specification has no chatbot-configuration lookup, so its generated Python client cannot provide this operation yet. Use a temporary HTTPX adapter against the proposed boundary and a controlled mock for this feature. Before changing code, check the admin OpenAPI specification and generated client as required by `muchabo-backend/README.md`. Once the admin team implements and documents the agreed endpoint, regenerate the specification and Python client using the documented workflows, then replace the temporary adapter with the generated operation in follow-up work. Never edit generated code manually. Until that integration is available, failed live lookups use the documented fallback.

## Lookup

Make one REST GET per valid, rate-admitted run to an operator-configured URL template containing the chatbot UUID. A proposed local template is:

```text
http://127.0.0.1:8086/chatbots/{chatbot_id}/configuration
```

`chatbot_id` denotes the chatbot, not a configuration ID. The admin service alone decides which of its configurations to return. It is not required to sort by creation time or version. A possible successful JSON representation, based on the existing domain attributes but **not** an asserted current endpoint, is:

```json
{
  "model": { "modelName": "deployment-model" },
  "prompt": "Answer questions concisely.",
  "temperature": 0.2,
  "version": "1"
}
```

The required consumed fields are `model.modelName` (non-empty string), `prompt` (string, including an empty string if admin supplies one), and `temperature` (finite JSON number; booleans are not numbers). Extra configuration fields and tool assignments are ignored; they are neither executed nor exposed. The eventual admin team may agree a different public representation; update this contract and the adapter together.

Use a bounded total lookup deadline of 2 seconds, finite connection/read timeouts, and a reused asynchronous client. Authenticate service-to-service only as agreed and supplied by the operator; callers never supply upstream credentials or URLs. Never log or return credentials, raw admin errors or response bodies.

## Outcomes

| Outcome | Runtime behavior |
| --- | --- |
| 2xx with usable configuration | Apply returned model, prompt and temperature. |
| Timeout, network failure, any non-2xx including 401, 403 and 404, malformed JSON, or invalid/missing required fields | Use the shared default and emit the public fallback event before text. |
| Task cancellation or client disconnect | Cancel and clean up; do not convert cancellation into fallback work. |

Default prompt: `You are a helpful assistant. Answer clearly and concisely. If you do not know, say so.` Default temperature: `0.2`. The operator supplies the default model name and model service details. If they are missing or unusable, send the fallback indication then a sanitized generation failure. Fallback following admin authorization denial is an explicit product decision; it never exposes the denied configuration and does not prove the chatbot exists or the caller is authorized.
