# Admin Configuration View Contract

## Navigation and access

- An authenticated reader or writer can reach the configuration view from existing admin navigation. The view loads the chatbot catalogue and separately offers a labelled chatbot UUID entry. Choose either to inspect the same chatbot. Invalid UUID input is reported without a request; unknown chatbot, denied access and load failure are distinct. Catalogue failure does not disable identifier entry.
- Present chatbot names and UUIDs; present empty, loading, denied and failed states without relying on color. Empty catalogue or configurations are not errors. On selection change, invalidate old data and ignore late responses for earlier selections.
- Read-only users can inspect but cannot access create, edit, activate, delete or tool-change controls. Writers can access them. Frontend role checks are presentation only: backend authorization remains authoritative. On 401/403, show access feedback and clear protected information.

## Configuration and assignment workflows

- List each configuration by UUID, version, creation time and returned active status. Duplicate or empty labels remain distinguishable. Indicate explicitly when none is active. Open details showing model identity/name, prompt, temperature, version, creation time, status and all assignments with tool name, server identity and active status.
- Create and edit forms contain model UUID, prompt, temperature and version. Preserve whitespace and empty prompt/version; reject missing model/temperature, noncanonical UUIDs, non-finite or unrepresentable numbers, temperatures outside 0 through 1.0 inclusive, and versions longer than 20 Unicode code points. Reject NUL and unpaired surrogates in writable text. Compare the original decimal input against the bounds before numeric conversion so rounding cannot turn an out-of-range input into 0 or 1; reject nonzero underflow rather than silently submitting zero. Unknown references are handled from the service response. No browsable model or tool catalogue is required.
- Display existing finite out-of-range temperatures without clamping or silently changing them; explain that a valid temperature is required to save a full edit. Do not block inspection, activation or assignment changes merely because a legacy value is out of range.
- Successful create/edit updates confirmed details. Activate uses the existing selection operation; then reload the list so both old and new statuses reflect service state. Inactive deletion requires an explicit confirmation with cancel; active deletion is unavailable and explained. Handle a stale active-delete rejection with the same explanation.
- Add an existing tool by UUID, toggle an assignment's status, or remove it by its assignment UUID. Show both active and inactive assignments. Handle duplicate and unknown tools as actionable errors; only a confirmed response may update the displayed state.
- Distinguish loading, validation, access, not-found, conflict and unexpected errors. Preserve unsaved input for a failed save; prevent duplicate submissions while pending. For a rejected stale operation, reload the relevant confirmed state. A failed refresh must not be displayed as current.

## Testable interface obligations

Every control has an accessible name and is keyboard operable; status and error instructions are textual, not color-only. Frontend behavior tests must cover every scenario in [spec.md](../spec.md), including independent list failure, races between selections, unconfirmed writes and reader/write roles. Service failures, non-unique labels and empty strings must not be collapsed into successful empty results. Integration tests must check generated-client request/response compatibility and backend authorization rather than relying solely on UI hiding.
