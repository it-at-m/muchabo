# Data Model: Chatbot Configuration View

## Existing entities

| Entity | Identity and attributes | Relationships and existing rules |
|--------|-------------------------|----------------------------------|
| Chatbot | UUID, name | Zero or more configurations; deletion is blocked while referenced. |
| Model | UUID, unique model name, up to 100 characters | Each configuration references exactly one existing model. |
| Chatbot configuration | UUID, prompt, `Double` temperature, version (at most 20 characters), creation timestamp | Exactly one existing chatbot and model; zero or more tool assignments. All listed fields are required; empty prompt/version and duplicate labels are permitted. Timestamp and identity survive edits. |
| MCP server | UUID, name, address | Has zero or more tools. Catalogue management is out of scope. |
| MCP tool | UUID, name, optional description | Exactly one server; can have assignments in multiple configurations. |
| Tool assignment | UUID, configuration, tool, active boolean | Exactly one configuration and tool; pair is unique even when inactive; active by default. Removing an assignment leaves the tool and configuration intact. |

Non-finite database temperature values are not a guaranteed domain behavior. JSON views cannot represent them: return a safe server failure rather than invalid JSON. No additional numeric range or nonempty-text restriction is added.

## Schema change and invariants

- Add `chatbot_config.is_active BOOLEAN NOT NULL DEFAULT FALSE` with a new versioned Flyway migration and a unique partial index over `chatbot_id` restricted to active rows. Existing configurations migrate to inactive; no selection is inferred from version or creation time.
- A chatbot has zero or one active configuration. An inactive configuration may coexist with any number of others, including duplicate version labels. Activation status of a configuration is separate from the active status of its tool assignments.
- Deleting an inactive configuration removes its assignments by the existing relationship/cascade but preserves chatbot, model, tools and server. A currently active configuration cannot be deleted by this feature. The partial index protects uniqueness; all application writers must use the locking protocol below to protect deletion and edit semantics.
- Server or tool catalogue lifecycle is not modified; the existing server-to-tool and tool-to-assignment cascades remain in force.

## State transitions and transactions

| Action | Preconditions | Outcome |
|--------|---------------|---------|
| Create | Chatbot/model exist; valid required fields | New identifier and timestamp; inactive; no assignments. |
| Edit | Configuration belongs to chatbot; model and fields valid | Change model/prompt/temperature/version, retaining ID, creation time and active status. |
| Activate | Configuration belongs to chatbot | Atomically deactivate the previous selection and activate target; repeating on the selected target is a no-op. |
| Delete | Configuration belongs to chatbot and is inactive | Delete configuration and assignments; preserve parent and catalogue records. |
| Assign tool | Configuration and tool exist; pair not already assigned | New active assignment with its own UUID. |
| Update assignment | Assignment belongs to configuration | Change only its active state. |
| Remove assignment | Assignment belongs to configuration | Remove only the assignment. |

For activation, deletion, configuration edits and assignment writes, lock the owning chatbot row in a transaction before reading or changing configuration state. This also serializes assignment writes against configuration deletion. Validate target ownership before any write. Activation deactivates the old record, flushes that change before activating the new one to satisfy PostgreSQL's immediate partial unique index, and commits both together. Roll back on any error. Use one lock ordering across paths. Do not allow stale persistence-context state or whole-row updates to restore a previous activation flag; refresh/clear after bulk updates or use managed updates with explicit flush. Serialize any future application writers following the same protocol.

Materialize detailed DTOs, including lazy model/tool/server data, inside a read transaction. Use a single consistent database snapshot for each detailed view so concurrent changes cannot combine mutually inconsistent data. Test actual migration and concurrency with PostgreSQL, not Hibernate's generated test schema.
