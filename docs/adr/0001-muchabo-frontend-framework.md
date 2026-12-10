# ADR: Framework for the MuChaBo chat frontend

| Status   | Accepted                               |
| -------- | -------------------------------------- |
| Author   | @shteenft                              |
| Voters   | @illuminate97 , @DomixD , @shteenft    |
| Drafted  | 2026-12-01                             |
| Accepted | 2026-12-10                             |

## Context

MuChaBo needs a chat interface that can be embedded in websites and used by citizens and employees. It must communicate with the existing MuChaBo backend using **AG-UI**, the agreed protocol for streamed messages and interactive agent events.

The interface must support accessible loading and error states, streamed answers, tool calls, suggestions, approvals, and transitions to human assistance. It must work for multiple bots without bot-specific frontend code.

A **web component** is a reusable HTML element that can be embedded in websites regardless of their frontend framework. Vue can build such elements.

Today, `muchabo-frontend/` is a Vue starter, not a working chat. `webcomponent/` is a separate Vue custom-element example that already uses Munich’s PatternLab Vue components.

## Decision

**Propose a Vue 3 web component using an existing AG-UI client library**, with Munich PatternLab components where they fit.

- Use Vue’s built-in custom-element support for embedding.
- Use existing UI components where suitable; implement only the missing chat-specific presentation.
- Connect to the MuChaBo backend through AG-UI, not a second agent runtime.
- Consider Storybook later if component documentation and isolated UI testing justify it. Storybook is a development tool, not the chat framework.
- Do not incorporate Viind code under its current license. Reassess CopilotKit if its ready-made components demonstrably reduce overall work without compromising the constraints below.

This is a **proposed decision**, subject to maintainer review and the validation described below.

## Options compared

| Criterion                    | Plain Vue + AG-UI client                                                                             | CopilotKit Vue                                                                                                  | Adapt Viind webchat                                                                                           |
| ---------------------------- | ---------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| **Starting point**           | Build the chat UI using Vue and reusable components.                                                 | Ready-made chat, sidebar and popup components, plus Vue APIs.                                                   | Existing embeddable chat widget with extensive configuration.                                                 |
| **Fit with MuChaBo**         | Matches the existing Vue stack and direct AG-UI boundary. More chat UI must be built and maintained. | Vue and AG-UI fit, but the recommended setup introduces Copilot Runtime.                                        | Built for Rasa and Viind’s platform, using Socket.IO; AG-UI adaptation would be needed.                       |
| **Embedding**                | Vue supports custom elements; styles and host-page interaction need testing.                         | Vue components would still need embedding and style integration.                                                | Supports embedded and overlay modes; its documentation states only one instance per page.                     |
| **Approvals**                | Build the approval presentation using AG-UI events; verify end-to-end resumption.                    | Provides interrupt APIs and an interrupt slot; compatibility with MuChaBo’s exact approval flow must be tested. | No MuChaBo AG-UI approval integration established by this review.                                             |
| **Design and accessibility** | Control over Munich design and accessibility; the team owns the work and verification.               | Customizable, but Munich styling and accessibility compliance remain to be verified.                            | Existing widget features may save UI work, but adaptation and accessibility compliance remain to be verified. |
| **License and operations**   | Vue, AG-UI client and PatternLab Vue are MIT-licensed.                                               | Vue package is MIT-licensed; supported production direct-agent mode is documented as an Enterprise feature.     | Project declares AGPL-3.0-only. Its code cannot simply be treated as MIT.                                     |
| **Maintenance**              | More MuChaBo-owned UI code, fewer product-specific dependencies.                                     | Less initial UI work potentially, but added product and possibly runtime or commercial dependency.              | React/React Native stack alongside Vue, plus an ongoing fork or adaptation.                                   |

### Implementation effort by capability

The ratings below compare relative implementation effort, not calendar estimates. They assume we use CopilotKit's Vue chat components; its UI, accessibility, and custom-element fit still need validation. Neither option removes backend work or the need to agree on the interface for each capability.

| Area                      | Vue + AG-UI client                                                                                                                               | CopilotKit Vue                                                                                                                                                         |
| ------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Basic chat**            | **Medium:** Build the message list, composer, streaming display, scrolling, and loading and error states.                                        | **Low–medium:** Ready-made chat components cover much of the surface; configure and adapt styling, labels, and error behavior.                                         |
| **Client integration**    | **Medium:** Bind client state to Vue; handle chatbot configuration, conversation lifecycle, fallback notices, cancellation, and errors.          | **Medium:** Configure the provider and agent; handle MuChaBo-specific events and errors. The production connection and licensing terms need confirmation.              |
| **Embedding**             | **Medium:** Package the custom element and test style isolation, host configuration, and browser security policies.                              | **Medium:** Still package and test the custom element; integrate CopilotKit styles with the host page.                                                                 |
| **Accessibility**         | **Medium–high:** Implement and verify keyboard, focus, screen-reader, and streaming behavior.                                                    | **Medium–high:** Verify and adapt the provided UI; accessibility compliance cannot be assumed.                                                                         |
| **Backend tool calls**    | **Medium:** Build appropriate status presentation and decide which tool details users may see.                                                   | **Low–medium:** Tool-rendering hooks can reduce presentation work; MuChaBo-specific rendering and backend integration remain.                                          |
| **Frontend actions**      | **Medium–high:** Register action definitions, validate and dispatch calls, execute permitted handlers, and return results in the next AG-UI run. | **Medium:** CopilotKit's `useFrontendTool` handles registration and result handling; we still define handlers, permissions, and host-page integration.                 |
| **Suggestions**           | **Low–medium:** Build suggestion UI and agree on how the backend communicates suggestions.                                                       | **Low–medium:** Suggestion UI and APIs are available; connect and verify MuChaBo's suggestion format.                                                                  |
| **Approvals**             | **High:** Build approval and denial UI, interrupted-run handling, and resumption; test the full flow.                                            | **Medium–high:** Interrupt APIs and UI hooks help, but approval presentation and compatibility with MuChaBo's denial and resumption flow need integration and testing. |
| **Human handover**        | **High:** Build the handover UI and integrate a human-support service.                                                                           | **High:** Human-support service integration and the domain-specific handover flow are still required.                                                                  |
| **Persistence**           | **Depends on requirements:** Build restore/history UI if needed; backend storage and authorization are separate work.                            | **Depends on requirements:** Connect and verify thread/history behavior; backend storage and authorization are separate work.                                          |
| **Additional operations** | **Low:** No additional agent runtime is proposed.                                                                                                | **Medium:** Operate Copilot Runtime, or confirm the terms for the documented production direct-agent option.                                                           |

CopilotKit mainly reduces chat UI work; it does not supply MuChaBo's backend capabilities. The current backend has no AG-UI chat endpoint, so backend tool calls, frontend actions, and persistence require backend implementation and agreed contracts for either option. Approvals and human handover also require backend or service support and agreed contracts.

### Why not CopilotKit now?

CopilotKit is the strongest alternative: its Vue package includes ready-made chat surfaces and supports AG-UI interrupts. However, its documented standard setup adds a server-side **Copilot Runtime** between the browser and the agent. That adds a service and integration boundary to an architecture that already has a MuChaBo runtime.

CopilotKit also documents a supported direct connection through `selfManagedAgents`, but identifies it as an Enterprise-plan feature. Its development-only direct connection is not recommended for production. Pricing and terms would need confirmation.

The plain Vue option avoids making either an additional runtime or a commercial feature necessary. This is not a claim that CopilotKit cannot meet the requirements: a targeted prototype could change the balance.

### Why not Viind now?

Viind offers a mature-looking, configurable widget, including embedded and overlay modes. Its current codebase is React/React Native rather than Vue and is designed around Viind/Rasa and Socket.IO, so substantial integration work may be needed.

More importantly, Viind declares **AGPL-3.0-only**. Modified or combined covered works can carry source-availability and licensing obligations; they cannot simply be redistributed as an MIT-only adaptation. Legal review and, if needed, alternative licensing permission would be required before incorporating code. This is not a legal opinion.

## Consequences

### Benefits

- Uses the existing Vue skills, tooling and custom-element example.
- Keeps the existing AG-UI interface and avoids a second agent runtime.
- Allows the team to apply Munich design requirements without adapting another product’s backend assumptions.

### Costs and risks

- The team must build and maintain chat-specific UI and prove accessibility; PatternLab alone does not establish WCAG 2.1 AA or BITV 2.0 compliance.
- Packaging Vue, PatternLab styles and the AG-UI client inside an embeddable element may affect bundle size and host-page compatibility.
- The existing frontend and web-component examples are scaffolds, not evidence that streaming or approvals work.
- Selecting plain Vue does **not** mean implementing AG-UI from scratch. Evaluate suitable existing client and UI capabilities first, as required by the [constitution](../../.specify/memory/constitution.md).

## Validation before acceptance and delivery

1. Build a small end-to-end proof using a stable, pinned AG-UI client and the Pydantic AI backend. Verify streamed messages, tool calls, errors, suggestions, and approval **including denial and resumption** against the [shared fixtures](../../contracts/bot-spec/fixtures/) and documented interface.
2. Test embedding on a representative host page, including style isolation, keyboard focus, responsive layout and content-security policy.
3. Check PatternLab components in the actual custom-element context; identify missing chat components rather than assuming full coverage.
4. Test WCAG 2.1 AA and BITV 2.0 requirements, including keyboard and screen-reader use, zoom, streaming announcements and approval states.
5. Confirm authentication, authorization, data handling, server-side conversation persistence and AI-to-human handover with the responsible backend and security owners.
6. Compare the resulting effort with a small CopilotKit prototype if ready-made components could materially reduce maintenance. Verify its production connection, licensing, accessibility and approval compatibility before reconsidering the decision.

## Sources

- [MuChaBo constitution](../../.specify/memory/constitution.md) and [frontend handoff](../../contracts/bot-spec/README.md)
- [Vue custom elements](https://vuejs.org/guide/extras/web-components.html)
- [CopilotKit Vue](https://docs.copilotkit.ai/vue), [runtime](https://docs.copilotkit.ai/vue/backend/copilot-runtime), [self-managed agents](https://docs.copilotkit.ai/vue/backend/self-managed-agents) and [interrupts](https://docs.copilotkit.ai/vue/human-in-the-loop/useInterrupt)
- [Viind README](https://gitlab.com/viind/sdp-webchat/-/blob/027c91111366fe11d0ae206248376a37a9824f5b/README.md), [package manifest](https://gitlab.com/viind/sdp-webchat/-/blob/027c91111366fe11d0ae206248376a37a9824f5b/package.json) and [license](https://gitlab.com/viind/sdp-webchat/-/blob/027c91111366fe11d0ae206248376a37a9824f5b/LICENCE)
- [Pydantic AI AG-UI integration](https://ai.pydantic.dev/ag-ui/)
- [AG-UI frontend tool-call flow](https://github.com/ag-ui-protocol/ag-ui/blob/main/docs/spec/1.0/events/tool-calls.mdx)
- [Storybook for Vue and Vite](https://storybook.js.org/docs/get-started/frameworks/vue3-vite)
