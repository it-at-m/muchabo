# Data Model: Minimal Agent Runtime

This design describes request-scoped values, not a database schema. In this release the runtime persists no conversation or configuration records for later chat requests; Langfuse may retain redacted conversation content as traces under the operator's retention policy. A conversation checkpointer may be specified separately in a future feature. See [contracts](contracts/) for wire-level representations.

## Chatbot reference

| Field | Rule |
| --- | --- |
| `chatbot_id` | Required UUID supplied by the caller; it identifies the chatbot, not a configuration or version. |

The administration service selects at most one configuration for this identifier. The runtime neither infers a current version nor queries the administration database directly.

## Effective agent configuration

| Field | Rule |
| --- | --- |
| `model_name` | Non-empty model identifier from admin or the deployed default model setting. |
| `prompt` | String from admin; built-in fallback is `You are a helpful assistant. Answer clearly and concisely. If you do not know, say so.` |
| `temperature` | Finite number from admin; fallback is `0.2`. |
| `source` | Request-scoped `admin` or `default`; only `default` is signaled to callers. |

Admin success requires a usable model name, prompt and temperature. Missing, malformed and non-finite values are lookup failures. Optional version, timestamp, chatbot information and tool assignments may be ignored; tools are never executed. The default model and service credentials are operator-supplied, never hardcoded. If the default model or connection is unusable, fallback is still signaled and generation fails visibly.

## Conversation input

| Field | Rule |
| --- | --- |
| `history` | Ordered user and assistant text messages only; omitted or empty means no history. |
| `current_message` | One user text message with at least one non-whitespace character. |

The current message follows the history. The configured system prompt is independent of caller messages and cannot be replaced by supplied roles. Conversation messages are request-scoped; no messages from earlier requests are retrieved. Caller-supplied IDs and protocol metadata are transport metadata, not proof of identity or persisted conversation state.

## Execution lifecycle

1. Validate the request and apply the per-source rate limit; reject without model execution on failure.
2. Attempt admin lookup with a bounded timeout. A valid response selects `admin`; any failure selects `default`.
3. Start the response stream. If `default`, emit a caller-visible fallback indication before any generated text, even if the model subsequently fails.
4. Forward incremental model text, then report either successful completion or a sanitized failure, never both.
5. On disconnect, cancel/close upstream work and release resources. There is no resumption state.

## Rate-limit state

An anonymous caller is keyed by its trusted source address. Keep timestamps for admitted requests using a monotonic clock in the rolling 60-second window, prune timestamps at or before the cutoff, and perform check-and-admit atomically. The 21st request during that window is rejected without an admin or model call; failures after admission still count. Expire idle keys without evicting active entries and resetting their quotas. This state is operational and transient, not conversation persistence. A single-process deployment is required for the in-memory limiter; multiple workers or replicas require a shared enforcement mechanism before deployment. Restart resets local limiter state; deployments requiring continuity must enforce the same limit at a trusted gateway. Proxy headers are ignored unless the immediate peer is explicitly trusted; deployers must configure the proxy boundary correctly.

## Operational trace

For every admitted run, the runtime attempts an internally identified trace containing a run observation, lookup observation and, if invoked, model observation. Runs with the same caller-supplied thread ID are grouped using a keyed pseudonymous session ID, not the raw thread ID, while the same Langfuse secret is in use; rotating that secret starts a new group. Traces include approved user messages, supplied history, generated responses, operational decision summaries and approved agent execution state. Configured secrets, recognizable credential patterns, request identifiers and source IP are redacted; unknown secrets in free text may escape detection. Raw caller-supplied IDs, chatbot UUID, source address, system prompts, raw upstream data and exception text are not intentionally exported. Tool calls remain unsupported in this release; if added later, their approved inputs and results must pass the same sanitizer. Details and the export boundary are in [tracing.md](contracts/tracing.md).

Trace records containing redacted conversation and execution content, and pseudonymous session associations, can persist in the operator-configured Langfuse deployment under its retention policy; they are not retrieved as history for future chat requests. This is distinct from a future conversation checkpointer, which is not part of this release. Operators must review access and retention before enabling tracing. Tracing is best-effort, and missing configuration or a lost collector does not change the run lifecycle.
