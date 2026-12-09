# Public Chat Runtime Contract

This is the planned `muchabo-backend/` interface. The frontend is not implemented or changed by this feature. Wire format follows AG-UI; examples show only this feature's supported subset.

## Request

`POST /public/chatbots/{chatbot_id}/runs` where `chatbot_id` is a UUID for a chatbot, not a configuration. No authentication is required; the server records an explicit anonymous context. JSON body is an AG-UI `RunAgentInput`:

```json
{
  "threadId": "thread-1",
  "runId": "run-1",
  "state": {},
  "messages": [
    { "id": "m1", "role": "user", "content": "What is Munich?" },
    { "id": "m2", "role": "assistant", "content": "A city in Germany." },
    { "id": "m3", "role": "user", "content": "What country did you mention?" }
  ],
  "tools": [],
  "context": [],
  "forwardedProps": {}
}
```

`threadId`, `runId`, message IDs and the AG-UI client's optional `protocolVersion` are protocol metadata; none implies stored conversation history. A pseudonym of `threadId` groups tracing records in Langfuse, as described in [tracing.md](tracing.md). The last message is the current user message and must contain a non-whitespace character. Earlier messages are ordered text-only `user` or `assistant` history. Omitted history means the message array contains only the current message. Empty `state`, `tools`, `context` and `forwardedProps`, including the official client's defaults, are accepted. Reject nonempty unsupported state, context, forwarded properties or tools; system/developer/tool/unknown roles; tool calls; multimodal content; malformed identifiers; or invalid messages with an actionable HTTP 422 before the admin or model call. Validate raw input before adapter conversion so unsupported data is not silently dropped. Accept the pinned client's supported `protocolVersion` rather than rejecting that field as an unknown extra.

The caller cannot select the prompt, model connection, admin URL or credentials. `threadId` and `runId` do not authorize or retrieve prior conversations. Future capabilities may add fields without changing the meaning of this chatbot UUID or the current and historical messages.

## Responses

Successful admitted runs return `Content-Type: text/event-stream`, with AG-UI JSON events in SSE `data:` frames. A typical successful run emits, in order:

1. `RUN_STARTED` with `threadId` and `runId`.
2. If lookup failed, `CUSTOM` with `name: "configuration_fallback"` and `value: {"message": "The default agent configuration is being used."}`.
3. `TEXT_MESSAGE_START`, one or more `TEXT_MESSAGE_CONTENT` deltas, and `TEXT_MESSAGE_END` for the assistant message.
4. `RUN_FINISHED` with the same thread and run IDs.

The fallback event always precedes generated text and is also sent if generation subsequently fails. A consumer **must subscribe to `configuration_fallback` and display its message**; a custom event is not automatically rendered by AG-UI clients. This requirement must be coordinated with the frontend before calling the fallback notice visible in a UI.

When model generation fails before or during text, send an AG-UI `RUN_ERROR` with a generic actionable message such as `The response could not be generated. Please try again.`; do not emit `RUN_FINISHED` for the failed run. A model stream ending without a terminal finish reason, or with a truncation reason such as `length`, is a failure even if the provider emitted a terminal chunk. Already-delivered text is partial. Do not expose provider exceptions, upstream bodies, credentials, configuration or stack traces. An `onRunErrorEvent` subscriber must handle `RUN_ERROR`; do not assume every client reports it as a transport exception. If the client disconnects, close/cancel upstream work; there is no resume state.

Invalid requests receive 422 with a useful explanation. After 20 admitted requests from a source address in the preceding rolling 60 seconds, return 429 with `Retry-After` and do not contact admin or model. Successful admission counts even if later processing fails. Source address and trusted proxy behavior are deployment requirements in [data-model.md](../data-model.md).

## Compatibility verification

Test `@ag-ui/client` `HttpAgent` pinned to `1.0.5` against the endpoint, including `protocolVersion`, empty default fields, multi-turn text history, `onCustomEvent` fallback before text, successful completion, run errors, HTTP validation/rate-limit failures and disconnect. Python contract tests must also cover these behaviors; the separate client check establishes interoperability rather than replacing backend tests.
