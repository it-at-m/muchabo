# Feature Specification: Chatbot Configuration View

**Feature Branch**: Not specified; no branch hook was registered.

**Created**: 2026-12-09

**Status**: Draft

**Input**: User description: "create chatbot config view in admin-backend quiz me for details", supplemented by answers requesting backend-only full configuration management, tools, the current active configuration and access to previous versioned configurations.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Retrieve the active configuration (Priority: P1)

As an authorized consuming system, I want to retrieve a chatbot's active configuration so that I can use the settings the administrator selected.

**Why this priority**: A single predictable active configuration enables consumers to use the intended chatbot settings.

**Independent Test**: Create two configurations, designate one active, and retrieve the active configuration for the chatbot as an authorized consumer.

**Acceptance Scenarios**:

1. **Given** a chatbot with an active configuration, **When** an authorized consumer requests its active configuration, **Then** it receives the chatbot and configuration identifiers, model name, prompt, temperature, version label and the assigned tools with their active states (FR-001, FR-002).
2. **Given** a chatbot without an active configuration or an unknown chatbot, **When** an authorized consumer requests its active configuration, **Then** it receives a clear non-success indication and no configuration is returned (FR-003).
3. **Given** a consumer without read access, **When** it requests configuration information, **Then** access is denied without revealing configuration contents (FR-011).
4. **Given** a retrieval failure, **When** a consumer requests the active configuration, **Then** it receives a failure indication distinct from an unknown chatbot or missing active selection (FR-003).

### User Story 2 - Create, inspect and update configurations (Priority: P1)

As an authorized administrator, I want to create and manage a chatbot's configurations and inspect previous versions, so that I can prepare and review changes to its behavior.

**Why this priority**: Configuration creation and inspection provide the data needed to manage the chatbot.

**Independent Test**: Create two configurations for an existing chatbot, list and inspect them, then update one and verify the persisted details.

**Acceptance Scenarios**:

1. **Given** an existing chatbot and model, **When** an administrator creates a configuration with a prompt, numeric temperature and version label, **Then** a distinct configuration is stored with those values, a creation time and no tool assignments; it is not automatically active (FR-004, FR-005).
2. **Given** a chatbot with multiple configurations, **When** an authorized reader lists them, **Then** every configuration is identified separately with its version label, creation time and active status, including configurations with duplicate labels (FR-006).
3. **Given** an existing configuration, **When** an authorized reader requests its details, **Then** its chatbot, model name, prompt, temperature, version, creation time, active status and tool assignments are returned (FR-006, FR-007).
4. **Given** an existing configuration, **When** an authorized administrator updates its model, prompt, temperature or version with valid values, **Then** the updated values persist and its identifier and creation time remain unchanged (FR-007).
5. **Given** invalid configuration information or a nonexistent referenced chatbot or model, **When** a create or update is attempted, **Then** no configuration change is saved and the caller receives an actionable error (FR-008).
6. **Given** an existing chatbot without configurations, **When** an authorized reader lists its configurations, **Then** the result is empty; an unknown chatbot instead produces a non-success indication (FR-006).
7. **Given** a consumer without write access, **When** it attempts a configuration or tool-assignment change, **Then** the change is denied and the stored data remains unchanged (FR-011).

### User Story 3 - Select and manage versions (Priority: P1)

As an authorized administrator, I want to select the active configuration and remove configurations I no longer need, so that the active view reflects my choice while other versions remain available for review.

**Why this priority**: Selection makes the active configuration unambiguous and enables deliberate changes.

**Independent Test**: Create two configurations, activate each in turn, inspect the list and active view, and delete the inactive one.

**Acceptance Scenarios**:

1. **Given** two configurations belonging to the same chatbot, **When** an administrator activates the second, **Then** it becomes the only active configuration for that chatbot and the first remains available as an inactive configuration (FR-009).
2. **Given** an inactive configuration, **When** an administrator deletes it, **Then** it and its tool assignments are removed while its chatbot, model, tools and other configurations remain (FR-010).
3. **Given** an active configuration, **When** an administrator attempts to delete it, **Then** deletion is rejected and the configuration remains active; the administrator is told to select another configuration first (FR-010).
4. **Given** a configuration belonging to another chatbot or an unknown configuration, **When** activation is requested for it, **Then** no active selection is changed and the caller receives a non-success indication (FR-009).
5. **Given** two simultaneous activation requests for configurations of one chatbot, **When** both requests finish, **Then** at most one configuration is active and the active view agrees with the final selection (FR-009).

### User Story 4 - Manage configuration tools (Priority: P2)

As an authorized administrator, I want to assign existing tools to configurations and control whether each assignment is active, so that each configuration has the intended capabilities.

**Why this priority**: Tool assignments are part of full configuration management, but core configuration access remains useful without them.

**Independent Test**: Assign an existing tool to a configuration, change its active state, inspect it, and remove the assignment.

**Acceptance Scenarios**:

1. **Given** an existing configuration and tool not already assigned to it, **When** an administrator assigns the tool, **Then** the assignment appears as active by default and includes the tool's identity, name, server identity and active state (FR-012).
2. **Given** an assigned tool, **When** an administrator changes its active state, **Then** the new state is reflected only in that configuration's assignment; the tool and other configurations' assignments remain unchanged (FR-012).
3. **Given** an existing assignment, **When** an administrator attempts to assign the same tool to the same configuration again, **Then** the duplicate is rejected even if the existing assignment is inactive (FR-012).
4. **Given** an existing assignment, **When** an administrator removes it, **Then** the assignment disappears without deleting the tool, its server or the configuration (FR-012).
5. **Given** an unknown configuration or tool, **When** an administrator attempts to create or change an assignment, **Then** no assignment is changed and a non-success indication is returned (FR-012).

### Edge Cases

- A chatbot may have no configurations or have configurations but no active selection; neither case returns a configuration as active.
- Duplicate version labels are permitted and do not identify a configuration uniquely. The list identifies records separately and does not infer activation from labels or timestamps.
- Activating a new selection replaces the previous selection atomically: no successful result may leave two active configurations for one chatbot.
- A configuration can have no tools. Inactive tool assignments remain visible and prevent duplicates until removed.
- Unknown chatbot, configuration, model or tool references and cross-chatbot activation requests fail without changing existing data.
- If a retrieval or change fails, the consumer receives a non-success indication; partial changes must not be presented as successful.
- A configuration can be edited after activation or while inactive; a version label does not imply immutability.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: The administration backend MUST provide authorized consumers with the single explicitly active configuration for a specified chatbot.
- **FR-002**: The active view MUST identify the chatbot and configuration and include the model name, prompt, temperature, version label, and all tool assignments with each tool's identifier, name, server identifier and assignment active state.
- **FR-003**: An unknown chatbot, a chatbot with no active configuration, denied access and retrieval failure MUST produce distinguishable non-success outcomes; no unrelated configuration may be returned.
- **FR-004**: Authorized administrators MUST be able to create configurations for existing chatbots using existing models, with prompt, numeric temperature and version label. Creation MUST assign a distinct identifier and creation time and initially leave tool assignments empty and the configuration inactive.
- **FR-005**: The feature MUST preserve existing domain rules: prompt, numeric temperature and version label must exist; version labels have at most 20 characters and need not be unique; each configuration references one existing chatbot and model. No additional temperature range or nonempty-text rule is implied.
- **FR-006**: Authorized readers MUST be able to list all configurations for a chatbot and inspect each individually. The list MUST include configuration identifiers, version labels, creation times and active status; an existing chatbot without configurations returns an empty list, while an unknown chatbot produces a non-success outcome.
- **FR-007**: Configuration details MUST include the fields listed in FR-002 plus creation time and active status. Authorized administrators MUST be able to update model, prompt, temperature and version, preserving configuration identity and creation time.
- **FR-008**: Invalid input, nonexistent references and updates to unknown configurations MUST be rejected without changing stored data, with an actionable indication of the reason. Configuration validation MUST apply the rules in FR-005.
- **FR-009**: Authorized administrators MUST be able to activate an existing configuration belonging to the specified chatbot. Activation MUST atomically replace any prior active selection, leaving at most one active configuration per chatbot and preserving all other configurations.
- **FR-010**: Authorized administrators MUST be able to delete inactive configurations. Deletion MUST remove their tool assignments but preserve their chatbot, model and tools. Deletion of an active configuration MUST be rejected with instructions to activate another configuration first.
- **FR-011**: Configuration reads MUST require read authorization; creation, updates, activation, deletion and tool-assignment changes MUST require write authorization. Unauthorized consumers MUST NOT receive protected configuration contents or make changes.
- **FR-012**: Authorized administrators MUST be able to assign existing tools to configurations, change an assignment's active state and remove assignments. New assignments are active by default, each configuration/tool pair is unique even when inactive, and changes affect only the targeted assignment. Views MUST identify each assigned tool, its name and server and its active state.
- **FR-013**: The feature MUST provide backend management and views only; visual administration, chatbot/model/tool/server catalogue management, tool execution and runtime changes are outside this feature.

**Scope acceptance**: Review the delivered changes and documented interface to confirm that only backend configuration management is added and the excluded capabilities are not introduced (FR-013).

### Key Entities *(include if feature involves data)*

- **Chatbot**: The identified subject with zero or more configurations and at most one explicitly selected active configuration.
- **Chatbot configuration**: A distinct record linked to one chatbot and model, with prompt, temperature, version label and creation time; it can be active or inactive.
- **Tool assignment**: A configuration-specific association with an existing tool and an active/inactive state. The same tool can be assigned to other configurations independently.
- **Model and tool**: Existing reusable catalog entries referenced by a configuration or assignment; their independent management is outside scope.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In 10 controlled active-configuration requests with a selected configuration, all 10 return the selected configuration and its specified fields for the correct chatbot.
- **SC-002**: In controlled checks of unknown chatbots, missing active selections, denied access and retrieval failures, 100% produce the specified non-success outcome without disclosing protected configuration contents.
- **SC-003**: In controlled checks of two configurations per chatbot, including duplicate version labels, 100% of activation changes leave exactly one selected configuration and preserve the other for inspection.
- **SC-004**: In a controlled end-to-end acceptance exercise, two authorized administrators independently create, inspect, update, activate and delete an eligible configuration and add, deactivate and remove a tool assignment without assistance.
- **SC-005**: In controlled checks of invalid changes and unauthorized writes, 100% leave existing configuration and assignment data unchanged and provide a non-success indication.

## Assumptions

- **Affected modules**: Implementation is limited to `admin-backend/`; consumers use its documented interface. `admin-frontend/` and `muchabo-backend/` are not modified by this feature, though the runtime's existing planned lookup needs coordination with the resulting contract.
- **Activation**: An administrator explicitly selects an active configuration; creating a configuration does not activate it. Existing chatbots initially have no active selection unless an administrator selects one. Deleting an active configuration is blocked rather than automatically selecting another. These are defaults for review.
- **Versions**: Previous configurations remain independently accessible but are not immutable snapshots. Editing an active or inactive configuration is allowed. Version labels are not unique and do not determine order or activation.
- **Security**: Existing project authentication and read/write authorization conventions are reused for administration and consuming services; no new role model is introduced.
- **Dependencies**: Chatbots, models, servers and tools are provisioned separately; this feature does not create or manage those catalog entries. A consumer requires access to the administration service.
- **Verification**: Automated behavior tests in the affected module must cover all acceptance scenarios and important edge cases, including authorization, concurrent activation and failure cases. Applicable module quality checks remain required.
