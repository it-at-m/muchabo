# Proposed Administration Chatbot Catalogue Contract

**Status**: Proposed addition to `admin-backend/`; not currently exposed. The backend controllers and DTOs remain the OpenAPI source of truth. Existing configuration and assignment operations are reused, with the temperature write-constraint change in [configuration-write.md](configuration-write.md); see the earlier [configuration contract](../../20261209-090220-chatbot-config-view/contracts/admin-chatbot-configuration.md) for all other behavior.

## List chatbots

`GET /chatbots` returns all chatbot summaries, sorted by UUID ascending for deterministic results. No pagination or filtering is added in this scope. Each summary contains exactly the existing chatbot identifier and name:

```json
[
  { "id": "22222222-2222-4222-8222-222222222222", "name": "Example chatbot" }
]
```

| Outcome | Contract |
|---------|----------|
| 200 | JSON array, including `[]` when there are no chatbots; entries are UUID `id` and string `name`. |
| 401 | Missing or invalid authentication; no catalogue data. |
| 403 | Authenticated without the read role; no catalogue data. |
| 500 | Retrieval failure; no partial list or internal details. |

Require the existing configuration read authority (`reader` or `writer`) before retrieving catalogue data. Add GET and HEAD `/chatbots` reader/writer security-filter matchers as well as service method authorization; the current catch-all only requires authentication. HEAD has the same status and headers as GET without a body. Use the project's bearer-token/resource-server behavior; do not weaken authorization or globally alter CSRF behavior. An unexpected retrieval failure follows the existing sanitized `INTERNAL_ERROR` convention and must never be converted to an empty list.

## Coordination and compatibility

- The feature requires this backend read interface so list selection works; direct identifier entry remains usable if the catalogue request fails. No chatbot creation, update, deletion, search or standalone catalogue management is included.
- Implement and test the endpoint and its source annotations first, regenerate `admin-backend/api-spec/admin-backend.yaml` using Springdoc, and regenerate the frontend client from it. Never hand-edit either generated output.
- Frontend accepts the complete array and keys entries by UUID; names may be duplicated or empty. Backend and frontend contract tests cover non-empty, empty, denied and failed retrieval outcomes. Existing configuration endpoints and runtime integrations are unaffected.
