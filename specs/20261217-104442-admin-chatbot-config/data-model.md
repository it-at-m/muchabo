# Data Model: Admin Chatbot Configuration View

## Persisted domain

Existing administrative data remains authoritative; this feature does not add persistent domain fields or a migration.

| Entity | Identity and data | Relationships and validation |
|--------|-------------------|------------------------------|
| Chatbot | UUID `id`, `name` | Zero or more configurations; at most one active configuration. The new read-only catalogue exposes `id` and `name`. |
| Configuration | UUID `id`, `chatbotId`, model, prompt, finite numeric temperature, version, creation time, `active` | Belongs to one chatbot and references one existing model. New and updated temperature is between 0 and 1.0 inclusive; previously stored out-of-range values remain readable. Version is at most 20 Unicode code points, and version and prompt may be empty or whitespace. Stored text cannot contain NUL or unpaired surrogates. Version is not a unique key. |
| Model | UUID and model name | Referenced by configurations. Input uses an existing model UUID; model catalogue management is excluded. |
| Tool assignment | Assignment UUID `id`, `toolId`, tool name, server UUID, `active` | Belongs to one configuration and references an existing tool. One assignment per configuration/tool pair regardless of active state. |
| Tool and server | Existing UUIDs and tool name | Referenced by assignments; adding or removing an assignment does not create or delete either entity. |

## Transitions and invariants

- Creation and update require canonical model UUID, prompt, version, and a finite representable temperature between 0 and 1.0 inclusive; nonzero numeric input that underflows to zero is rejected. Check the original numeric value against both bounds before binary conversion so rounding cannot admit an out-of-range value. Creation yields a distinct inactive configuration with no assignments. Editing replaces those four fields while preserving identity, creation time, active status and assignments.
- Do not alter or reject reads of previously stored finite out-of-range temperatures. Full updates of such records require the administrator to supply an in-range value; activation and assignment changes preserve the stored value. No automatic migration or clamping is performed.
- Activating a configuration replaces the active selection for that chatbot atomically; other configurations remain. Deleting an inactive configuration removes its assignments; deletion of an active configuration is rejected.
- Assigning a tool starts active; toggling changes only that assignment, and removal deletes only the assignment. Duplicate assignment attempts fail even if the existing assignment is inactive.
- Backend operations serialize relevant writes but provide no optimistic version or lost-update detection: a valid concurrent edit may overwrite another. Do not promise a conflict for changes the service accepts.

## Frontend view state

| State | Purpose and safeguards |
|-------|------------------------|
| Catalogue | Loading, loaded (possibly empty), or failed independently of identifier entry. Entries are keyed by chatbot UUID. |
| Chatbot selection | User-entered UUID or catalogue choice resolves to one chatbot UUID. Clear prior configuration and detail data on selection change; discard responses belonging to an obsolete selection. |
| Configuration list/detail | Loading, loaded, empty, not found, denied or failed. List entries are keyed by configuration UUID, never by version. Active state comes only from returned `active` flags. Detail and assignment responses must belong to the current selection. |
| Edit draft | Separate model UUID, prompt, temperature input and version from confirmed data. Keep user input on validation/write failure; show it as unsaved. Distinguish an empty temperature from numeric zero and validate finiteness before submission. |
| Mutation | Pending, confirmed or failed for the selected target. Prevent duplicate submissions; only show success after a successful response. Refresh affected list/detail after success or a stale-target rejection. If refresh fails, mark data unavailable/stale rather than asserting a current state. |
| Access | Read/write capability derived from the existing role state for presentation; the service independently enforces authorization. Clear protected data on access denial. |

Details of representations and UI behavior are in [contracts](contracts/).
