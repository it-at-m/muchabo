# Feature Specification: Admin Chatbot Configuration View

**Feature Branch**: Not specified; no branch hook was registered.

**Created**: 2026-12-17

**Status**: Draft

**Input**: User description: "create chatbot config view in admin-frontend quiz me for details". The user requested full configuration management, chatbot selection from a list or by identifier, management of existing tool assignments, and a temperature range of 0 through 1.0 inclusive.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Find a chatbot and inspect its configurations (Priority: P1)

As an authorized administrator, I want to find a chatbot and inspect its configurations so that I can understand its current and previous settings.

**Why this priority**: Finding a chatbot and understanding its settings are the foundation of the administration workflow.

**Independent Test**: Open the same chatbot from the chatbot list and by its identifier, then inspect its active and inactive configurations.

**Acceptance Scenarios**:

1. **Given** an authorized reader and an available chatbot list, **When** the reader selects a chatbot, **Then** its configurations are shown (FR-001, FR-002).
2. **Given** an authorized reader and a valid chatbot identifier, **When** the reader enters the identifier, **Then** the same chatbot's configurations are shown; an invalid or unknown identifier produces an actionable error without showing another chatbot's data (FR-001, FR-004).
3. **Given** a chatbot with multiple configurations, including duplicate or empty version labels, **When** the reader opens its view, **Then** each record is distinguishable and its version, creation time and active status are shown (FR-002).
4. **Given** a selected configuration, **When** the reader inspects it, **Then** the model, prompt, temperature, version, creation time, active status and assigned tools, including their names, server identities and assignment states, are displayed (FR-003).
5. **Given** an empty chatbot list, no configurations or no active selection, **When** the reader opens the relevant view, **Then** the corresponding state is clearly communicated; no active selection is inferred (FR-001, FR-004).
6. **Given** an access denial or a retrieval failure, **When** the reader opens the chatbot list or a configuration view, **Then** the view distinguishes the failure from an empty result and does not present unrelated or stale data as current (FR-004, FR-011).

### User Story 2 - Create, edit and select configurations (Priority: P1)

As an authorized administrator, I want to create and edit configurations and select the active one so that I can manage the chatbot's behavior.

**Why this priority**: Administrators need to prepare changes and explicitly select the configuration in use.

**Independent Test**: Create two configurations for a chatbot, edit one, activate each in turn, and verify the details and active status after returning to the view.

**Acceptance Scenarios**:

1. **Given** an existing chatbot and model, **When** a writer creates a configuration with a prompt, numeric temperature and version label, **Then** it appears as a separate inactive configuration with no assigned tools (FR-005).
2. **Given** an active or inactive configuration, **When** a writer saves changes to its model, prompt, temperature or version, **Then** the saved values appear in its details and its identity and creation time remain unchanged (FR-005).
3. **Given** invalid values, a temperature below 0 or above 1.0, or an unknown model, **When** the writer attempts to save, **Then** the view explains the problem and does not present the change as saved (FR-006, FR-011).
4. **Given** two configurations for one chatbot, **When** a writer activates the inactive one, **Then** it is shown as active and the previous active configuration remains available as inactive (FR-007).
5. **Given** an activation or save failure, **When** the writer attempts the change, **Then** the view reports the failure and does not present the requested change as successful (FR-007, FR-011).
6. **Given** a temperature of exactly 0 or exactly 1.0, **When** a writer creates or updates a configuration with otherwise valid values, **Then** the change is accepted and the saved temperature is shown (FR-006).
7. **Given** a previously stored configuration with a temperature outside 0 through 1.0, **When** a reader inspects it, **Then** the stored value remains visible; **When** a writer edits it, **Then** saving requires a valid temperature and does not silently modify the stored value (FR-003, FR-005, FR-006).

### User Story 3 - Remove inactive configurations (Priority: P2)

As an authorized administrator, I want to remove an inactive configuration so that obsolete configurations do not clutter the chatbot's settings.

**Why this priority**: Cleanup is useful after configurations have been created and selected.

**Independent Test**: With active and inactive configurations present, delete the inactive one and attempt to delete the active one.

**Acceptance Scenarios**:

1. **Given** an inactive configuration, **When** a writer requests deletion and confirms it, **Then** the configuration disappears from the list and its assignments are removed; the chatbot, model, tools and other configurations remain (FR-008).
2. **Given** a deletion confirmation, **When** the writer cancels, **Then** the configuration remains unchanged (FR-008).
3. **Given** an active configuration, **When** a writer attempts to delete it, **Then** deletion is prevented and the view explains that another configuration must be activated first (FR-008).

### User Story 4 - Manage tool assignments (Priority: P2)

As an authorized administrator, I want to assign existing tools to a configuration and control their status so that the configuration has the intended capabilities.

**Why this priority**: Tool assignments complete configuration management independently of basic settings.

**Independent Test**: Add an existing tool to a configuration, disable and re-enable it, and remove the assignment while verifying its effects.

**Acceptance Scenarios**:

1. **Given** an existing tool not assigned to a configuration, **When** a writer assigns it, **Then** it appears as active with its name and server identity (FR-009).
2. **Given** an assigned tool, **When** a writer disables or enables its assignment, **Then** the displayed state changes for that configuration only (FR-009).
3. **Given** an assigned tool, **When** a writer removes the assignment, **Then** it no longer appears on that configuration; the tool, server and other configurations are preserved (FR-009).
4. **Given** a tool already assigned to the configuration, including an inactive assignment, **When** a writer attempts to add it again, **Then** the duplicate is rejected with an explanation and the existing assignment is unchanged (FR-009, FR-011).
5. **Given** an unknown tool or a failed assignment change, **When** the writer submits the change, **Then** the view explains the failure and does not present it as successful (FR-009, FR-011).

### User Story 5 - Use the view with appropriate access and accessibility (Priority: P1)

As a reader or writer, including someone using a keyboard or assistive technology, I want controls appropriate to my permissions and accessible instructions so that I can use the view safely.

**Why this priority**: Authorized access and accessibility apply to every workflow.

**Independent Test**: Inspect configurations as a reader, exercise a change as a writer, and navigate the flows using keyboard and accessible control names.

**Acceptance Scenarios**:

1. **Given** a reader without write permission, **When** the reader opens the view, **Then** configuration and tool changes are unavailable while permitted details remain readable (FR-010).
2. **Given** an unauthorized user or a denied change, **When** access or a write is attempted, **Then** protected details are not disclosed and the view reports the denial without presenting a change as saved (FR-010, FR-011).
3. **Given** keyboard or assistive-technology use, **When** a user navigates and operates the included controls, **Then** controls are keyboard operable and meaningfully named, and instructions and errors do not rely on color alone (FR-012).

### Edge Cases

- A chatbot may have no configurations or have configurations but no active selection; neither condition is a retrieval failure.
- Duplicate and empty version labels are permitted and do not uniquely identify configurations or determine which one is active.
- A configuration may have no tools. An inactive assignment is still visible and prevents another assignment of the same tool.
- Prompt and version may be empty or whitespace, version has a maximum of 20 characters, and a new or updated temperature must be a finite number between 0 and 1.0 inclusive, representable without overflow or nonzero underflow in the system's numeric format.
- Existing configurations with temperatures outside 0 through 1.0 remain readable and unchanged. A full edit must replace an out-of-range value with a valid one; activation and unrelated tool operations do not silently modify it.
- A chatbot, model, configuration or tool can become unavailable while the view is open. Errors must not be confused with successful changes or a different chatbot's data.
- A configuration may change or become active elsewhere before a requested change; the view must report a rejected operation and refresh or otherwise show the confirmed state rather than claim success.
- A chatbot list or its data source can be unavailable independently of identifier entry; the failure must be visible and identifier entry must remain available.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Authorized readers MUST be able to find and open a chatbot's configuration view both by selecting a chatbot from a list and by entering its identifier. The list MUST identify each chatbot by name and identifier, show an empty state when appropriate, and report loading failures; identifier entry MUST remain available when the list fails.
- **FR-002**: The view MUST list the selected chatbot's configurations with version labels, creation times and active status, distinguishing records even when labels are duplicated or empty.
- **FR-003**: The view MUST allow authorized readers to inspect a configuration's model, prompt, temperature, version, creation time, active status and assigned tools, including each tool's name, server identity and assignment status.
- **FR-004**: The view MUST distinguish an empty configuration list, absent active selection, invalid or unknown chatbot identifier, access denial and retrieval failure, without exposing protected data to unauthorized users or presenting unrelated data as current.
- **FR-005**: Authorized writers MUST be able to create configurations for a chatbot and edit the model, prompt, temperature and version of active or inactive configurations. A newly created configuration MUST be inactive and have no tool assignments; editing MUST preserve its identity and creation time.
- **FR-006**: Configuration creation and updates MUST accept temperatures from 0 through 1.0 inclusive, provided they are finite and representable without overflow or nonzero underflow in the system's numeric format; they MUST reject values outside that range without changing saved data. The view MUST accept a reference to an existing model, prompt and version values including empty or whitespace text, and a version of at most 20 characters. Invalid or missing required values and unknown model references MUST be reported without presenting a successful save. Previously stored out-of-range temperatures MUST remain readable and unchanged until explicitly corrected.
- **FR-007**: Authorized writers MUST be able to activate a configuration for the selected chatbot. After confirmation, the view MUST show the newly active configuration and any previously active configuration as inactive, preserving other configurations.
- **FR-008**: Authorized writers MUST be able to delete inactive configurations after explicit confirmation and cancel deletion without changes. The view MUST prevent deletion of an active configuration and explain that another configuration must first be activated. Successful deletion removes its assignments without deleting its chatbot, model, tools or other configurations.
- **FR-009**: Authorized writers MUST be able to assign an existing tool, enable or disable an assignment, and remove an assignment. Newly added assignments are active; a duplicate assignment, including one already inactive, MUST be rejected with an explanation. Changes MUST affect only the selected configuration's assignment and MUST NOT delete the underlying tool or server.
- **FR-010**: The view MUST honor existing read and write authorization. Users without read access MUST NOT receive protected configuration contents; users without write access MUST NOT be offered configuration or assignment changes.
- **FR-011**: The view MUST report failed loads, invalid input, access denial, unavailable references, conflicts and failed changes with an actionable explanation. It MUST NOT report unconfirmed changes as successful; after a rejected stale change, it MUST refresh or otherwise display confirmed state.
- **FR-012**: Interactive controls MUST be keyboard operable and have meaningful names; instructions and errors MUST be understandable without relying on color alone.
- **FR-013**: The feature MUST provide configuration and assignment administration only. Creating or maintaining chatbot, model, tool or server catalogues, executing tools and changing chatbot runtime behavior are outside scope.

**Scope acceptance**: Verify that chatbot selection and configuration and assignment administration are provided, while independent catalogue maintenance, tool execution and runtime changes are not introduced (FR-001–FR-013).

### Key Entities *(include if feature involves data)*

- **Chatbot**: The named, identified subject of configuration, with zero or more configurations and at most one active selection.
- **Configuration**: A distinct record with a model, prompt, temperature, version label, creation time and active status.
- **Tool assignment**: A configuration-specific association with an existing tool, its server and an active or inactive state.
- **Model and tool**: Existing catalogue entries referenced by configurations and assignments; their independent management is outside scope.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In a usability check, at least 9 of 10 authorized participants open a chatbot using each selection method and identify its active configuration without assistance.
- **SC-002**: In controlled checks, 100% of configurations for a selected chatbot are represented separately, including duplicate or empty version labels, and displayed details match the saved settings.
- **SC-003**: In controlled checks, 100% of empty, missing, denied and failed-load cases display the appropriate distinct state without displaying unrelated protected settings.
- **SC-004**: In a usability check, at least 9 of 10 authorized writers complete a configuration lifecycle—create, edit, activate and delete an inactive configuration—and a tool-assignment lifecycle—add, disable, enable and remove—without assistance.
- **SC-005**: In controlled checks of invalid values, duplicate assignments, active-configuration deletion, unauthorized changes and rejected stale changes, 100% provide an explanation and do not present the attempted change as successful.

## Assumptions

- **Affected modules**: The requested view targets `admin-frontend/`. The existing administration service provides configuration and assignment management. The current documented service does not expose a chatbot catalogue list; delivering the requested list requires an agreed data source and potentially a documented `admin-backend/` interface change, to be resolved during planning. This dependency is not a mandate to implement catalogue maintenance.
- **Model and tool selection**: Existing model and tool identifiers can be supplied by an administrator; a browsable model or tool catalogue is not assumed. Referenced entries are provisioned independently.
- **Existing behavior**: Creating a configuration does not activate it. Existing active and inactive configurations can be edited; labels are not unique and do not determine activation. The new temperature restriction applies to create and update, not retroactively to stored values or activation.
- **Security**: Existing read and write permissions apply; this feature does not introduce a new role model.
- **Verification**: Automated behavior tests in affected modules must cover the acceptance scenarios and important edge cases, including accessibility and permission behavior; applicable module checks remain required.
