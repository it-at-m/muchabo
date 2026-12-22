# Research: Admin Chatbot Configuration View

## Chatbot list source

**Decision**: Add an authenticated, reader/writer-authorized `GET /chatbots` returning UUID and name for every chatbot in deterministic UUID order, including those without configurations. Add matching GET/HEAD filter authorization and method-level authorization; return an empty array only for a successful empty result. Contract: [chatbot-catalogue.md](contracts/chatbot-catalogue.md).

**Rationale**: The schema and repository already contain the records, but there is no catalogue endpoint. The list is an explicit feature requirement and cannot be reliably derived from configuration endpoints, which require a known chatbot UUID. A small read-only interface requires no migration and preserves module boundaries.

**Alternatives considered**: Identifier-only entry fails the requested list selection. Guessing IDs, maintaining a static browser list or coupling directly to the database would give incomplete or stale data and violate the documented interface boundary. A full catalogue-management feature adds unrequested scope.

## Configuration management and validation

**Decision**: Reuse the existing configuration and tool-assignment operations and use their UUIDs for identity. Provide manual UUID inputs for existing model and tool references. Tighten both backend create/update and frontend validation to require temperatures from 0 through 1.0 inclusive, finite and representable without nonzero underflow. Compare the original decimal against the limits before binary rounding. Preserve existing finite legacy values for reads, activation and tool operations, but require correction on full update. Also validate 20 Unicode code points, writable text and canonical UUIDs; show safe backend errors for unknown references.

**Rationale**: The backend already implements the requested lifecycle, active-selection rule, parent scoping, authorization and assignment uniqueness, but currently accepts temperatures outside the user's newly requested range. Enforcing the change only in the UI would leave other writers unrestricted. Existing data must not be silently changed. There are no model/tool browse endpoints and catalogue maintenance is excluded. See `admin-backend/src/main/java/de/muenchen/oss/muchabo/chatbot/ChatbotConfigService.java` and `dto/ChatbotConfigRequestDTO.java`.

**Alternatives considered**: New model/tool catalogues increase scope without being required. Nonempty text rules would reject valid existing data. Silently clamping or migrating old temperatures would change user data; leaving backend writes unrestricted would miss the requested constraint. Counting JavaScript UTF-16 units as characters would incorrectly reject valid supplementary Unicode text. Binary conversion before range validation can silently turn an out-of-range or tiny nonzero input into an accepted boundary.

## Concurrency, errors and confirmed state

**Decision**: Keep confirmed state separate from edits, guard against late responses for prior selections, reload relevant data after successful operations and rejected stale-target operations, and visibly mark failed refreshes unavailable. Apply request authorization on the backend even when the UI hides write controls.

**Rationale**: Configuration summaries and details arrive separately; requests can resolve out of order. The existing backend serializes operations and rejects some stale targets but has no optimistic revision, so a stale valid edit may overwrite a more recent one. Version labels are not revisions. Avoid presenting unconfirmed or failed writes as successful.

**Alternatives considered**: Optimistic local updates risk false success. Treating the version label as a revision is incorrect. Adding a revision protocol or broad lost-update guarantees changes the API and domain beyond the agreed requirements.

## Interfaces and security

**Decision**: Expose the new endpoint via the existing backend controller/service/repository pattern, regenerate the Springdoc document, and generate the frontend client. Reuse reader/writer roles and protect both request-filter and method paths. For browser integration, verify actual gateway-to-backend bearer-token forwarding and audience/role propagation with the local stack; use the existing OAuth2 gateway session and a backend-route token relay if forwarding is absent, without putting tokens into browser storage or relaxing backend authorization.

**Rationale**: Controllers and DTOs are the backend's OpenAPI source of truth; the frontend client is generated. `ApiFactory` uses same-origin credentials and CSRF headers but does not attach a bearer token itself, while the backend is a resource server. The stack's backend route has no explicit token-relay filter, so successful browser-to-service authentication cannot be assumed from mocked JWT tests.

**Alternatives considered**: Manually editing generated code or exposing private backend internals violates module boundaries. Backend-only mocked security tests cannot prove the browser login path. Anonymous backend access or storing a bearer token in browser code weakens security; introducing a separate login mechanism duplicates existing infrastructure.

The frontend user-info store currently reads roles from the first `resource_access` entry. Replace that assumption with the non-secret frontend build setting `VITE_ADMIN_ROLE_CLIENT_ID`, set to the backend's `refarch.security.client-id`. Select only its matching entry and fail closed with no roles if configuration or entry is absent; test unrelated first entries and role combinations. Before the read-only MVP, exercise a real reader gateway session; later exercise writer and unauthorized flows. The generated client raises response errors that require status/code mapping rather than assuming the old handwritten response handler applies.

## Frontend composition

**Decision**: Add a protected file-based route and a role-filtered drawer entry, use the existing role composable and `ApiFactory`, Composition API and Vuetify components, and add German messages to `admin-frontend/src/locales/de.json`. Reuse `YesNoDialog` for deletion if its accessible behavior meets the contract. Keep persistent inline loading, empty and error states even if transient snackbar feedback is also used.

**Rationale**: These are the established module conventions. The generated API client in an existing working tree can be stale; regenerate it from the published backend OpenAPI before implementing. The repository already has Vitest, Vue Test Utils, Pinia testing and jsdom, so new test dependencies are unnecessary.

**Alternatives considered**: A parallel router, custom HTTP stack, fixed-language labels or snackbar-only errors would duplicate infrastructure or obscure important state. Editing generated files would be overwritten on the next client generation.

## Accessibility and verification

**Decision**: Follow existing Vue, Vuetify and locale conventions, use labeled keyboard-operable controls and textual statuses, and cover all scenarios with behavior tests. Execute backend `mvn clean verify`, frontend `npm run lint` and `npm run test`, plus real browser/gateway checks and the specified usability checks.

**Rationale**: The constitution requires accessible interfaces, automated tests for scenarios and important edge cases, and module-specific checks. Human usability rates are distinct from automated test results.

**Alternatives considered**: Color-only indicators, implementation-only unit tests, or mocked roles alone do not demonstrate required accessibility, behavior or real authentication. New dependencies are not needed for the proposed view.
