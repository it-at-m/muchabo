# MuChaBo Constitution

## Core Principles

### I. Simplicity First

Simplicity limits **how much machinery** a feature uses, never **how well** it meets its
requirements. Quality obligations (correct behavior, validation at boundaries, error handling,
security, data protection, accessibility, tests, and documentation) are never reduced for
simplicity's sake. Added machinery MUST satisfy a present requirement or applicable quality
obligation and MUST be justified against simpler existing facilities.

- Simplicity MUST have the highest priority in implementation choices across all four parts,
  while satisfying every applicable requirement and principle. Every feature MUST use the
  simplest maintainable implementation that meets its specification; line count alone MUST NOT
  determine simplicity.
- **Traceability:** every added module, class, public function, setting, dependency, and file
  MUST trace to an accepted feature requirement, an applicable constitutional obligation, or a
  documented implementation necessity. Additions without such justification MUST be removed.
  Existing artifacts outside the feature's scope MUST NOT be removed solely because they do
  not trace to the current specification.
- **Built-in first:** implementations MUST use built-in features of the chosen frameworks and
  existing libraries before adding custom code. The MuChaBo backend MUST prefer Pydantic AI
  agent specs, capabilities, toolsets, deferred tools for approvals, the AG-UI adapter, MCP
  toolsets, and instrumentation; the admin backend MUST prefer Spring Boot facilities.
  Frontends MUST prefer existing UI components and the AG-UI client library. When a plan adds
  custom code, it MUST name the built-in it evaluated and why that built-in does not suffice.
- **Trust the framework:** code MUST validate at system boundaries (incoming requests,
  external responses, bot specs, configuration) and MUST NOT re-validate, re-wrap, or
  re-handle what the framework or an earlier boundary already guarantees.
- **One source of truth:** contracts, schemas, fixtures, and settings MUST exist in exactly
  one location. Other places MUST link to or generate from that location and MUST NOT copy it.
- **Scoped applicability:** a principle's obligations apply to a feature when the feature
  touches the surface the principle governs (for example, approval rules once a feature adds
  tools). Within a touched surface, the full quality bar applies; untouched surfaces MUST NOT
  receive preparatory scaffolding.
- Code MUST NOT introduce redundant wrapper layers around Pydantic AI or other core libraries.
  Thin adapters MAY be introduced for a present interface, security, or compatibility requirement
  when existing facilities do not suffice; the plan MUST document that requirement and assessment.
- Code MUST NOT introduce abstract base classes, interfaces, factories, or registries for a
  single implementation. An abstraction MUST have a second real use before introduction.
- Code MUST NOT introduce plugin systems, generic frameworks, custom state-management layers,
  or configuration options without an explicitly requested requirement.
- Code MUST NOT implement hypothetical future requirements (YAGNI) or add a dependency when
  the standard library or an existing dependency already covers the need.
- Contributors SHOULD prefer deleting redundant code over adding code, because reducing the
  maintained surface is preferable when both changes meet the same requirement.

**Rationale:** Every line is maintenance cost, and coding agents tend to overengineer. Small,
traceable code is easier to make and keep correct, so simplicity serves quality rather than
competing with it.

### II. Config over Code

- Bot behavior MUST be defined only by the bot spec. The MuChaBo backend and frontend MUST
  contain no bot-specific code; adding or changing a bot MUST require no code change or
  redeployment.
- Bot specs MUST map as directly as possible onto Pydantic AI agent specs rather than create
  a parallel custom agent format. Platform fields MUST cover the bot's system prompt, model,
  tools, MCP servers, knowledge sources, start suggestions, guardrails, approval requirements,
  and handover rules as needed by its specification.
- The admin backend MUST validate bot specs against the same schema used by the MuChaBo
  backend. Specs MUST be versioned, and the runtime MUST load a spec through the admin
  backend API at request time and identify the version used for execution. Published spec versions
  MUST be immutable. A resumed pending action MUST load its originating version rather than silently
  adopting the currently active version, as required by the human-oversight principle.
- The admin backend MUST be the single source of truth for the bot specification schema and API contract. Bot specification DTOs and their validation constraints MUST be defined in the admin backend. The admin backend MUST validate bot specs against these definitions before accepting or publishing them.
- The admin backend MUST expose the bot specification contract through its OpenAPI specification. The OpenAPI specification MUST be used to generate the admin frontend API client and types. The MuChaBo backend MUST consume the same authoritative contract and MUST NOT independently define or maintain a competing bot specification schema. Generated models and types SHOULD be used in the respective consumers where supported. Runtime validation MUST enforce the constraints defined by the authoritative contract, including constraints that cannot be fully expressed in OpenAPI.
- Specs MUST be versioned, and the runtime MUST load a spec through the admin backend API at request time and identify the version used for execution. Published spec versions MUST be immutable. A resumed pending action MUST load its originating version rather than silently adopting the currently active version, as required by the human-oversight principle.
- Invalid specs MUST fail fast with a clear validation error before bot execution.


**Rationale:** One authoritative bot specification contract enables consistent validation and generation across all platform components while allowing one shared runtime to serve many bots without duplicated implementations.

### III. Stateless, Scalable Runtime

- The MuChaBo backend MUST keep no conversation state in process memory between requests.
  Conversation history and pending approvals MUST be persisted externally.
- Any runtime instance MUST be able to continue any conversation, including a pending approval,
  from persisted state and authorised per-request context.
- I/O MUST be asynchronous throughout the MuChaBo runtime; request execution MUST NOT depend
  on blocking network or persistence operations.

**Rationale:** External state and asynchronous I/O enable horizontal scaling and reliable resumption.

### IV. Security and Data Protection by Design

- Public citizen bots and internal employee bots MUST have distinct trust levels. Public users
  MUST be treated as untrusted, including anonymous or lightly authenticated users; internal
  users MUST be authenticated and subject to role-based content and tool access.
- Both backends MUST authenticate every request according to its access policy, including
  service-to-service calls. Public anonymous access MUST use an explicit anonymous access
  context and MUST NOT grant employee privileges. The admin frontend and backend MUST be
  restricted to authorised administrators.
- Per-request user identity, tenant, and roles MUST be passed through Pydantic AI dependencies
  into tools, retrieval, and MCP calls. Each access MUST enforce least privilege; internal
  content access MUST be governed by LDAP/IdP authorisation. A bot spec MUST NOT elevate the
  caller's permissions.
- User input, retrieved content, and tool output MUST be treated as untrusted and MUST NOT
  override authorisation or approval controls through prompt injection.
- Secrets MUST NOT appear in code, bot specs, or frontend bundles. Credentials MUST be supplied
  through runtime configuration and MUST NOT be committed or embedded in build artifacts.
- All parts MUST comply with GDPR through data minimisation and defined retention periods.
  Logs and Langfuse traces MUST contain no unmasked personal data; masking MUST occur before
  telemetry is emitted.
- Admin endpoints and routes MUST be protected by Keycloak OAuth 2.0 / OIDC and role-based
  access control. The Spring Boot admin backend MUST enforce role-based access using
  the component's documented method-level authorisation facilities. Gateway-to-backend traffic
  MUST pass validated JWTs for authenticated requests; explicitly permitted anonymous requests
  MUST retain the anonymous access context required above.
- Unauthenticated public endpoints for the chat web component MUST use explicitly configured
  public routes, with strict input validation and enforced rate limits. These endpoints MUST
  use the explicit anonymous access context required above and MUST NOT grant employee privileges.
- CSRF protection MUST remain enabled unless an exception is explicitly configured and its
  rationale is documented. RefArch security configuration conventions are recorded in
  `docs/guide/development-standards.md`.

**Rationale:** Different trust levels require enforced access boundaries and protection of personal data.

### V. Human Oversight

- Sensitive tool calls MUST require human approval before execution, using Pydantic AI deferred
  tools and AG-UI interrupts that the MuChaBo frontend renders as approval requests.
- Trusted platform or tool policy MUST classify sensitive actions and define their minimum
  approval requirements. Actions that change external data, disclose restricted data, or commit
  the caller to a transaction MUST be classified as sensitive. Bot specs MAY strengthen these
  requirements but MUST NOT weaken them.
- Bot-specific approval requirements MUST be defined in the bot spec. Pending actions MUST persist
  their originating bot spec version, tool identity, and exact arguments. Approval decisions MUST
  be bound to that pending action and checked against the approving user's current permissions
  and current trusted platform or tool policy before resumption.
- Resumption MUST use the immutable originating execution context. If that context is unavailable
  or the action must change, the original approval MUST be invalidated; any replacement action
  MUST satisfy current approval policy and obtain a new approval where required.
- Bots MUST support handing a conversation to a human agent, such as Zammad, with full context
  within the authorised scope and data-protection rules. Specs MAY permit taking the
  conversation back after handover.
- Bots MUST never claim to be human. Citizens MUST be clearly told when they are talking to AI,
  and the frontend MUST identify a transition between AI and human assistance.

**Rationale:** Human control and transparent handover preserve accountability for sensitive actions.

### VI. Observability

- Every bot run MUST be traced end to end in Langfuse through Pydantic AI's built-in
  OpenTelemetry instrumentation, covering LLM calls, tool calls, sub-agent calls, token usage,
  and cost.
- Traces MUST carry bot id, bot spec version, conversation id, and session/user id. Identifiers
  MUST be pseudonymised or masked where necessary to meet the data-protection principle;
  anonymous users MUST remain identifiable only within their permitted session context.
- Both backends MUST write structured logs that support correlation and diagnosis without
  disclosing secrets or unmasked personal data.

**Rationale:** Correlated traces and logs make bot behavior, failures, and costs explainable.

### VII. Clean, Maintainable Code

- All parts MUST use typed code: Python MUST have full type hints, TypeScript MUST use strict
  mode, and Java MUST avoid raw types and unchecked suppressions without a documented reason.
- Linter, formatter, and type-checker checks MUST pass in CI with no exceptions. For the admin
  backend these are the checks configured in its Maven build (Spotless, PMD, and SpotBugs
  with the findsecbugs plugin).
- Modules MUST have small, single responsibilities, and implementation MUST be explicit rather
  than rely on hidden behavior. Code MUST follow the affected component's established naming
  and structure.
- Dead code and commented-out code MUST NOT be retained. Unrelated refactoring MUST NOT be
  bundled with a feature unless its necessity is explained in the plan.

**Rationale:** Consistent, typed, focused code is easier for humans and agents to change correctly.

### VIII. Documentation

- Every public module, class, function, and component MUST have a short docstring or the
  language-appropriate documentation comment.
- Comments MUST explain why a choice was made and clarify non-obvious logic; they MUST NOT
  merely narrate what the code obviously does.
- The bot spec format and bot spec API MUST be documented with examples, including validation,
  versioning, and error behavior. AG-UI integration interfaces MUST also be documented.
- Significant architecture decisions MUST be recorded as short architecture decision records
  (ADRs). Changes to setup, configuration, public behavior, or operating procedures MUST update
  the relevant README or `docs/` guidance in the same change.
- All backend endpoints MUST be documented via OpenAPI.

**Rationale:** Concise, current documentation makes contracts and design intent usable without guesswork.

### IX. Testing and Quality Gates

- Every part MUST have unit tests for core logic. MuChaBo backend unit tests MUST use Pydantic
  AI test models instead of real LLM calls.
- Contract tests MUST cover the bot spec API and format and the AG-UI event stream, and MUST
  run on both sides of each interface.
- Integration tests MUST cover persistence and MCP interactions, including conversation and
  pending-approval resumption where affected.
- Each bot MUST have an evaluation/regression suite that passes before a spec or model change
  goes live. Failed evaluations MUST block activation of the change.
- Tests MUST remain as simple as the code and assert observable behavior. Every acceptance
  scenario and edge case in the specification MUST map to at least one test. Test frameworks
  and fixtures MUST NOT be added beyond what the tested behavior requires, and tests MUST NOT
  exist only to compare duplicated artifacts with each other.
- Applicable tests and quality gates MUST pass before merge. Documentation-only changes MUST
  be checked for consistency, references, and formatting.
- The Spring Boot admin backend MUST pass Maven verification, including Spotless, PMD,
  SpotBugs, and find-sec-bugs checks.
- Both frontends (`admin-frontend/` and `muchabo-frontend/`) MUST pass ESLint,
  Prettier, `vue-tsc`, and Vitest. Verification commands are documented in
  `docs/guide/development-standards.md`.
- Supply-chain checks MUST maintain CycloneDX SBOM generation and Trivy scanning. Applicable HIGH
  and CRITICAL findings MUST block merge and release unless a maintainer approves a time-bounded
  risk treatment for a finding without an available fix, documenting compensating controls and a
  remediation owner. Applicable lower-severity findings MUST have a tracked remediation decision.
  False positives and non-applicable findings MUST have documented evidence; suppressions MUST
  identify an owner and review date. Risk treatments and suppressions MUST be reviewed by that
  date and MUST NOT silently disable scanning.

**Rationale:** Focused tests and bot evaluations protect contracts and behavior without needless machinery.

### X. Production Readiness

- The agent framework (Pydantic AI) and tracing SDK (Langfuse) are the core libraries subject to
  the stable-major requirement: their directly selected versions MUST be stable releases with a
  major version of at least 1. Other direct dependencies MUST use production-supported releases;
  a `0.x` version alone does not disqualify a release. Any other direct prerelease dependency MUST
  have a documented present requirement, compatibility assessment, and maintainer approval.
- Required upstream dependencies MAY use `0.x` or prerelease versions when required by the
  selected libraries' declared dependency constraints. They MUST remain compatible with those
  constraints and MUST be resolved to exact versions in committed lockfiles. This includes
  coordinated OpenTelemetry dependencies required by the stable Langfuse SDK.
- Direct runtime dependencies MUST have exact pinned versions and a documented upgrade path;
  the complete resolved dependency graph MUST be recorded in committed lockfiles.
- Dependency changes MUST update manifests and committed lockfiles together. Builds MUST use
  locked installation paths, including frozen Python dependencies and clean npm installations
  where configured.
- All Python operations MUST use `uv` commands in local development, coding-agent sessions,
  CI, and container builds. Manage interpreters with `uv python`, dependencies and environments
  with `uv` commands, and execute Python scripts, diagnostics, tests, linters, and type checkers
  through `uv run`. Direct interpreter paths, bare `python`/`python3`, `pip`, and standalone
  Python-tool invocations MUST NOT bypass uv. Project execution MUST use `uv run --frozen`
  after lockfile creation; dependency installation MUST use `uv sync --frozen`.
- External calls MUST have explicit timeouts and bounded retries. Retry policy MUST account
  for side effects so an approved action is not inadvertently executed twice.
- Users MUST receive a meaningful response on failure instead of a raw error. Responses MUST
  preserve data-protection rules, while structured logs and traces provide diagnostic detail.

**Rationale:** Stable, reproducible dependencies and controlled failures make the platform operable.

### XI. User Experience

- The MuChaBo frontend MUST use plain, understandable language for citizens and meet
  WCAG 2.1 AA and BITV 2.0 accessibility requirements.
- Both frontends MUST show clear loading, error, and approval states. These states MUST be
  accessible and distinguish pending work from actions requiring a user's decision.
- The MuChaBo frontend MUST render streamed messages, tool calls, start suggestions, and
  approval requests from AG-UI without bot-specific UI code.

**Rationale:** Clear, accessible interaction lets citizens and employees use bots with confidence.

## Technology and Operational Constraints

MuChaBo is the Munich Chatbot Framework & Platform, serving many LLM-powered chatbots and agents
for use cases such as retrieval-augmented generation over knowledge sources, guided forms, and
FAQs. It hosts public bots for citizens and internal bots for employees.

The platform MUST retain four parts with these responsibilities:

1. **Admin frontend** (`admin-frontend/`): administrators create, edit, version, and test bot
   specifications through this internal SPA for staff/administrators behind Keycloak SSO.
2. **Admin backend** (`admin-backend/`): owns and stores bot specifications, validates them,
   and exposes them to the MuChaBo backend through the bot spec API. This Java Spring Boot
   service serves administrative APIs, not citizen/employee chat runtime endpoints.
3. **MuChaBo backend** (`muchabo-backend/`): one shared core runtime loads a bot spec from
   the admin backend at request time and executes the bot accordingly, using Python with
   FastAPI and uv. Citizen/employee chat runtime endpoints belong to this backend.
4. **MuChaBo frontend** (`muchabo-frontend/`): citizen and employee chat UI, implemented as
   an embeddable micro frontend/web component for existing webpages and Munich web portals
   (e.g. muenchen.de). It communicates with the runtime via AG-UI and renders streaming and
   interactive events.

The application MUST follow the it@M Reference Architecture (RefArch), separating internal
administration from public citizen-facing interfaces. Both frontends MUST communicate with
their respective backends through one `refarch-gateway`. All external traffic, including
public AG-UI chat traffic, MUST route through this gateway; direct exposure of backend
services is forbidden. Local port conventions are documented in
`docs/guide/development-standards.md`; deployed configuration is authoritative.

Parts MUST communicate only through documented interfaces. The bot spec API defines the admin
backend-to-runtime boundary; AG-UI defines the runtime-to-chat-frontend boundary. The admin
frontend MUST access specifications through the admin backend API. Parts MUST NOT read another
part's database or rely on its private internals. Any embedding surface such as
`muchabo-frontend/` MUST respect the same frontend boundary rather than introduce another
runtime or bot-specific code.
Interface changes MUST identify affected consumers and preserve compatibility or document a
coordinated migration path.

The following technology decisions are fixed:

- **Agent framework:** Pydantic AI. The MuChaBo backend MUST use Pydantic AI's agent execution
  rather than a custom agent loop.
- **Tracing:** Langfuse, fed by Pydantic AI's built-in OpenTelemetry instrumentation.
- **Frontend protocol:** AG-UI, through Pydantic AI's built-in backend adapter and an existing
  AG-UI client library on the frontend.
- **External tools:** MCP, through Pydantic AI's built-in MCP support.
- **Model access:** LiteLLM as the model gateway; runtime model calls MUST use that gateway.
- **Admin backend:** Java with Spring Boot, under base package `de.muenchen.oss.muchabo`.
  MapStruct MUST be used for mapping between DTOs and domain models within the admin backend. Mapping implementations MUST use MapStruct-generated code; manually implemented mapping logic MUST NOT be used where MapStruct can handle the mapping. Mapping and validation MUST remain separate responsibilities.
- **Admin persistence:** PostgreSQL as the primary database. All admin-backend schema changes
  MUST use versioned Flyway SQL migrations.
- **Frontend implementation:** Both UIs MUST use TypeScript, Vue 3, Vite, and VueI18n.
  German MUST be the default UI language. Component syntax, translation layout, and import
  conventions are documented in `docs/guide/development-standards.md`.
- **Admin UI components:** `admin-frontend/` MUST use Vuetify. PatternLab components MUST NOT
  be used in the admin frontend.
- **Chat web component UI:** The chat frontend SHOULD follow the official City of Munich
  corporate design unless an embedding context requires otherwise;
  `@muenchen/muc-patternlab-vue` MAY be used for this. Vuetify MUST NOT be used in the chat
  frontend.

The supporting stack is Python with FastAPI and uv for the MuChaBo runtime, Java with Spring
Boot and Maven for the admin backend, Vue 3 with TypeScript and Vite for frontend surfaces, and
container execution where Docker configuration exists. Exact versions MUST be recorded in
manifests and lockfiles rather than duplicated here.
Replacing a fixed technology decision MUST require a constitutional amendment.

Administrative controllers/services MUST remain separate from public citizen-facing
controllers, respecting the backend responsibilities and documented interface boundaries
above. The Spring Boot admin backend MUST support the `local` profile with `stack/` Docker
Compose and the `no-security` profile for isolated local development.

Operational and component-level conventions in `docs/guide/development-standards.md` MUST be
followed and kept consistent with component documentation and configuration. They MAY be updated
through a normal reviewed pull request without a constitutional amendment, provided no
constitutional principle or fixed technology decision changes.

The project MUST retain its MIT licensing and follow `CODE_OF_CONDUCT.md`. Contributions that
introduce third-party code or dependencies MUST identify applicable licensing obligations.

## Development Workflow and Review

Contributors MUST follow `CONTRIBUTING.md`: describe enhancements in an issue tagged
`enhancement`, work on a feature branch, and submit a pull request. Every specification, plan,
and pull request MUST be checked against all applicable principles and architecture constraints.

Plans MUST identify affected parts, interfaces, security context, verification, and any spec or
model evaluation required for activation. Plans MUST list what is explicitly **not built** in the
feature, and MUST record a simplicity review before tasks are generated: could the same
behavior and quality be delivered with a smaller maintained surface or more built-ins? Any added
complexity, including a new abstraction, new dependency, or custom code where a framework
built-in exists, MUST be justified in the plan's **Complexity Tracking** section or rejected.
A justification MUST establish a present requirement and explain why existing facilities do not
meet it; it MUST NOT waive a prohibition in this constitution.

Task generation MUST include verification required by applicable constitutional obligations even
when the feature specification does not explicitly request tests. Plans and tasks MUST map each
acceptance scenario and specified edge case to new or existing tests, identify affected contract
and integration tests, and include bot evaluation gates where applicable. Optional-test wording
in generic templates or commands MUST NOT override these obligations.

Pull requests MUST state intended behavior, affected components, verification results, and
compatibility or migration impact. Reviewers MUST reject unsubstantiated complexity and failing
quality gates. Required checks MUST pass before merge; bot evaluation gates MUST pass before
spec or model activation. Governance conflicts MUST be resolved by correcting the change or
amending this constitution, not by granting ad hoc exceptions.

## Governance

This constitution MUST take precedence over all other project guidance. `CONTRIBUTING.md`,
component READMEs, `docs/`, specifications, and plans MUST operate within its rules. Simplicity
is the highest-priority design principle, not permission to bypass security, oversight,
accessibility, or quality requirements.
This constitution governs all `/speckit.specify`, `/speckit.plan`, and `/speckit.analyze`
workflows. Any architectural deviation MUST require amending this constitution before
implementation, following the amendment procedure below.

Amendments MUST be proposed through a pull request with a rationale, affected principles,
compatibility impact, and required migration or documentation follow-up. A project maintainer
MUST approve an amendment before adoption. Every amendment MUST update the constitution version
and last amended date, preserving the original ratification date once confirmed.

Versions MUST use semantic versioning: MAJOR for removed or redefined principles or other
backward-incompatible governance changes; MINOR for new principles, new sections, or materially
expanded compatible guidance; PATCH for clarifications and other non-semantic corrections.
Governance dates MUST use ISO format `YYYY-MM-DD` once known.

Compliance reviews MUST occur for every spec, plan, and pull request and again when their scope
changes. Maintainers MUST ensure that fixed technology decisions, Complexity Tracking
justifications, and required quality gates are respected. Amendments MUST identify dependent
guidance requiring follow-up. The temporary Sync Impact Report MUST be removed before the
amended constitution is committed.

**Version**: 3.1.0 | **Ratified**: 2026-11-17 | **Last Amended**: 2026-12-01
