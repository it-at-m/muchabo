# Feature Specification: Create a Configured Chatbot

**Feature Branch**: `4_view_chatbot_config`

**Created**: 2026-12-01

**Status**: Draft

**Input**: User description: "Generate the relevant controller, repository, service and dto classes for the existing data model in the admin backend, which are required to create a chatbot using a chatbot configuration"

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Create a chatbot with its initial configuration (Priority: P1)

As an authorized administrator, I want to create a named chatbot with an initial configuration so that its intended behavior and model are recorded together.

**Why this priority**: A chatbot with a usable initial configuration is the core outcome of the request.

**Independent Test**: With an existing model and valid configuration information, create a chatbot and verify that the returned and subsequently retrieved records contain the requested values and their relationship.

**Acceptance Scenarios**:

1. **Given** an authorized administrator and an existing model, **When** they submit a valid chatbot name, model reference, prompt, temperature and version label, **Then** a new chatbot and its initial configuration are saved together, and their identifiers, submitted values and configuration creation time are returned.
2. **Given** a successfully created chatbot, **When** the administrator retrieves it by its returned identifier, **Then** they can see the chatbot and its initial configuration with the same values and associated model.
3. **Given** a chatbot creation request without tool assignments, **When** the request is valid, **Then** the chatbot and configuration are created with no tool assignments.
4. **Given** a request that cannot be completely saved, **When** creation fails, **Then** no chatbot, configuration or tool assignment from that request remains and the administrator receives a meaningful failure response.

### User Story 2 - Configure available tools (Priority: P2)

As an authorized administrator, I want to associate existing tools with the initial configuration so that the chatbot's intended capabilities are recorded for that configuration.

**Why this priority**: Tool assignments are optional but are part of the existing configuration model.

**Independent Test**: Create a chatbot using an existing model and two existing tools, specifying one inactive tool, and inspect the resulting configuration.

**Acceptance Scenarios**:

1. **Given** existing tools, **When** the administrator includes each tool once in a valid creation request, **Then** the configuration contains exactly those tool assignments and an assignment is active by default if its state was omitted.
2. **Given** an existing tool, **When** the administrator explicitly marks its assignment inactive, **Then** the saved and returned assignment is inactive without changing the tool itself.
3. **Given** a request containing a repeated tool or a tool that does not exist, **When** creation is attempted, **Then** the request is rejected with an explanation and no part of the new chatbot is saved.

### User Story 3 - Reject invalid or unauthorized creation (Priority: P1)

As an administrator, I want invalid requests and unauthorized access to be rejected clearly so that incomplete, invalid or unapproved chatbots are not created.

**Why this priority**: Validation and access control protect the integrity of administrative configuration.

**Independent Test**: Submit invalid creation details and attempt creation and retrieval with different access rights; verify the outcomes and absence of unintended records.

**Acceptance Scenarios**:

1. **Given** a creation request missing a required value, exceeding a stated length limit, using an invalid configuration, or referencing a model that does not exist, **When** it is submitted, **Then** creation is rejected with an explanation identifying the problem and no part of the chatbot is saved.
2. **Given** an unauthenticated person or a person without administrative write permission, **When** they attempt creation, **Then** access is denied and nothing is created.
3. **Given** a person without administrative read permission, **When** they attempt to retrieve a chatbot, **Then** access is denied without disclosing its configuration.
4. **Given** an authorized reader and an unknown chatbot identifier, **When** they request that chatbot, **Then** they receive a meaningful not-found response.

### Edge Cases

- Names up to 100 characters and version labels up to 20 characters satisfy the existing length limits; values one character longer are rejected.
- Required values cannot be missing. Empty text, whitespace, temperature values and version labels remain subject to the shared configuration validation rules rather than invented constraints.
- Identical chatbot names are permitted; each successful creation has a separate identity. A version label is not assumed to be unique or to identify an active version.
- A missing model or tool, or a repeated tool, causes the request to fail without partial records. No additional guarantee is made for concurrent changes to referenced records.
- An explicitly inactive tool stays inactive; omission of the state defaults to active. Existing tool and model records are not modified.
- If the shared configuration validation cannot be completed, creation fails safely and reports a meaningful error rather than accepting an unvalidated configuration.
- Failure responses must not disclose secrets, personal data or internal diagnostic details.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The administrative backend MUST let an authenticated administrator with write permission create a chatbot and exactly one initial configuration in a single creation action.
- **FR-002**: The action MUST accept a chatbot name and configuration values for an existing model, prompt, numeric temperature and version label, plus zero or more existing tools with optional active states.
- **FR-003**: The action MUST save the chatbot, configuration and requested tool assignments as one all-or-nothing operation; failure MUST leave none of the new records behind.
- **FR-004**: The created chatbot and configuration MUST have separate identifiers, the configuration MUST reference the created chatbot and selected model, and its creation time MUST be set automatically.
- **FR-005**: The creation result MUST include the chatbot and configuration identifiers, name, model reference, prompt, temperature, version label, creation time, and each assigned tool's identity and active state.
- **FR-006**: An authenticated administrator with read permission MUST be able to retrieve a created chatbot by its identifier, including the initial configuration and the details listed in FR-005. An unknown identifier MUST produce a not-found response.
- **FR-007**: The system MUST reject missing required values, chatbot names longer than 100 characters, version labels longer than 20 characters, nonnumeric temperatures, nonexistent model or tool references, and duplicate tool references in one configuration. It MUST identify the validation problem in the response.
- **FR-008**: Before accepting a configuration, the system MUST validate it against the same applicable configuration rules used by the chatbot runtime; invalid configurations or unavailable validation MUST prevent creation with a meaningful error.
- **FR-009**: Each tool assignment MUST be scoped to the new configuration, be active by default when no state is supplied, and preserve an explicitly supplied active or inactive state. Creating assignments MUST NOT modify the referenced tools or model.
- **FR-010**: Creation MUST require administrative write permission; retrieval MUST require administrative read permission. Unauthenticated or unauthorized requests MUST be denied without creating records or exposing configuration details.
- **FR-011**: The system MUST return a meaningful, non-sensitive failure response for validation, authorization, not-found and save failures, without exposing secrets, personal data or internal diagnostics.
- **FR-012**: The system MUST allow separate chatbots to have identical names and MUST NOT treat a version label as unique, published or currently active merely because it was supplied at creation.

### Key Entities *(include if feature involves data)*

- **Chatbot**: A named administrative record with its own identifier; this feature creates it with an initial configuration.
- **Chatbot configuration**: A record belonging to one chatbot and referencing one existing model, with prompt, temperature, version label, creation time and optional tool assignments.
- **Model**: An existing reusable model referenced by the configuration; its creation and modification are outside this feature.
- **Tool and assignment**: An existing tool provided by a server, linked at most once to the new configuration through an assignment with its own active state.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In acceptance testing, 100% of valid creation requests produce one chatbot and one initial configuration whose returned values match the submitted values and can be retrieved afterward.
- **SC-002**: In acceptance testing, 100% of invalid, unauthorized and deliberately failed creation attempts leave no partial chatbot, configuration or tool assignments.
- **SC-003**: In a representative acceptance exercise, at least 90% of authorized administrators complete a valid creation with an existing model and optional tools on their first attempt, within 5 minutes, excluding preparation of model and tool data.
- **SC-004**: For every tested invalid field or missing reference, administrators receive a response identifying the problem; no tested failure response exposes secrets, personal data or internal diagnostics.
- **SC-005**: In acceptance testing, all tested tool assignments retain their requested state, including the default active state, and existing models and tools remain unchanged.

## Assumptions

- This feature provides administrative creation and retrieval needed to verify the result, not a new administrative user interface, chatbot execution, model or tool management, editing, deletion, publication, activation or a version-selection lifecycle.
- Models and any selected tools already exist and their identifiers are available to the administrator through existing means or separately delivered capabilities.
- A creation request supplies the initial configuration as part of the new chatbot rather than attaching a previously persisted configuration, since the existing model associates each configuration with exactly one chatbot.
- Existing administrative authentication and read/write permissions apply; read access does not imply write access.
- The admin backend defines the authoritative configuration contract and validation rules, and the runtime consumes that contract and enforces the same applicable rules. Existing storage constraints are a baseline, not proof that a configuration is valid for runtime use. No claim is made that creation alone publishes or activates a version; any later publication must meet the constitution's immutability and evaluation requirements.
- The 5-minute usability target starts with the required values and references already available and is a target for acceptance, not a claim of measured performance.
