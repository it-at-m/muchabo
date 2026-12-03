
# MuChaBo Constitution

## Core Principles

### I. Simplicity

Solutions MUST use the simplest maintainable approach that meets the accepted requirements.
New dependencies, abstractions, and configuration MUST address a current need; speculative
functionality MUST NOT be added.

**Rationale:** A smaller maintained surface makes changes easier to understand and verify.

### II. Testing and Behavior

Every feature's acceptance scenarios and important specified edge cases MUST map to automated
behavior tests that verify observable outcomes. Affected modules MUST also run their established
tests and quality checks. Tests MUST exercise the relevant behavior rather than implementation
details alone. Before committing, the code formatter and static code analyzer defined by each
affected module MUST pass.

**Rationale:** Behavior tests demonstrate that the system fulfills its agreed requirements.

### III. Independent Modules

MuChaBo MUST retain four modules: admin frontend, admin backend, MuChaBo backend, and MuChaBo
frontend. Each module MUST own its technology stack and responsibilities. Modules MUST
communicate through documented interfaces rather than depend on another module's private
implementation details.

**Rationale:** Explicit boundaries let each module evolve with its own technology stack.

### IV. Accessibility

User-facing interfaces MUST be accessible and understandable. Interactive controls MUST be
operable by keyboard and expose meaningful names to assistive technologies. Instructions and
error messages MUST describe what users need to do without relying on color alone.

**Rationale:** People with different abilities and assistive technologies must be able to use
the platform.

## Module Boundaries

The admin frontend and admin backend provide the administrative interface and services. The
MuChaBo frontend and MuChaBo backend provide the chat interface and runtime. Each module's
technology choices and module-specific conventions MUST be documented with that module rather
than fixed by this constitution. Interface changes MUST identify affected modules and document
any necessary coordination.

## Development Workflow

Before opening a pull request, contributors MUST run and pass the applicable tests and quality
checks for each affected module, including the behavior tests required by this constitution.
Before each commit, contributors MUST run and pass each affected module's defined code formatter
and static code analyzer.
Changes that do not affect executable behavior MUST be checked for consistency and formatting.
GitHub Actions MUST run the checks configured for the pull request.

Specifications and plans MUST identify acceptance scenarios, important edge cases, affected
modules, and the corresponding behavior tests. Developers MUST review changes for compliance
with the applicable principles.

## Governance

This constitution governs project specifications, plans, and implementation. Developers MUST
document proposed amendments and their rationale, review them, and record the adopted version;
developers choose the approval workflow. Compliance MUST be reviewed for specifications,
plans, and changes to the extent that the principles apply.

Versions MUST follow semantic versioning: MAJOR for incompatible governance changes, MINOR
for new principles or materially expanded compatible guidance, and PATCH for clarifications
and other non-semantic corrections. Amendments MUST update the version and last-amended date.
The ratification date MUST record the actual adoption date once developers approve this
constitution.

**Version**: 1.1.0 | **Ratified**: 2026-12-03 | **Last Amended**: 2026-12-03
