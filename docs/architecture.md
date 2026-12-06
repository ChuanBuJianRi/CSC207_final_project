# Architecture and design rationale

## Scope and dependency direction

This document describes the integrated StudyDesk delivery: Todo planning, durable
Notes, Calendar, Weather, and the Agent responsibility/extension refactor.

The arrows below mean **source-code dependencies**, not the order of runtime calls.
`AppBuilder` is the composition root: it constructs concrete implementations and
injects them into interfaces. That outermost assembly code may know every layer.

![Production dependency overview](diagrams/dependencies.svg)

```mermaid
flowchart TB
    A[AppBuilder composition root] -. constructs and injects .-> V[Swing views]
    A -. constructs and injects .-> IA[Controllers and presenters]
    A -. constructs and injects .-> DA[SQLite and API adapters]
    A -. constructs and injects .-> UC[Use cases and boundary interfaces]
    V --> IA
    V -->|review boundary and DTOs| UC
    IA --> UC
    IA --> E[Entities]
    V --> E
    DA -->|implements ports| UC
    DA --> E
    UC --> E
```

| Layer | Actual examples | Responsibility and boundary |
| --- | --- | --- |
| Entities | `Task`, `Note`, `Memory`, `WeatherReport`, `Event` | Domain state; no dependency on Swing, storage, adapters, or use cases. |
| Use cases and ports | `AddTaskInteractor`, `CreateNoteInteractor`, `AgentInteractor`, `AgentSettingsInteractor`, data-access interfaces | Validate and coordinate application operations using injected boundaries. Inner code does not import concrete SQL/HTTP/Swing classes. |
| Interface adapters | `TodoController`, `NotesPresenter`, `AgentToolDispatcher`, `SettingsController`, view models | Translate user/model operations and use-case output. Presenters update view models rather than manipulating widgets. |
| External adapters | `SqliteTaskDAO`, `SqliteNoteDAO`, `SqliteVectorDataAccess`, `OpenaiClient`, `XweatherWeatherClient`, `AppSettings` | Implement ports using SQLite, model HTTP protocols, weather HTTP, or local configuration files. |
| UI | `MainFrame`, `TodoPanel`, `NotesPanel`, `AgentDraftCard` | Display state, capture events, and keep UI interaction on Swing's event thread. |
| Assembly | `AppBuilder` | Select implementations and connect modules without putting SQL/HTTP details into use cases. |

### Automated dependency checks

`src/test/java/architecture/ArchitectureTest.java` checks compiled production classes:

1. Entities depend only on entities and Java classes.
2. Use cases depend only on use cases, entities, and Java classes.
3. Interface adapters do not depend on concrete storage, views, application assembly,
   Swing/AWT, or JDBC.
4. Data-access implementations do not depend on presentation or assembly.
5. Views do not depend on concrete data access or JDBC.
6. Agent, note and Todo tool adapters do not depend on concrete Interactors.
7. Model protocol implementations do not perform network or database I/O.
8. Agent use cases do not depend on network, JDBC, file or stream I/O.

These checks run with the ordinary test suite. They do not prove the absence of
business logic in a view, correct threading, all SOLID properties, or complete user
stories. They check specific dependency constraints, not an architecture score.

## Agent responsibility boundaries

The detailed [Agent SOLID mapping and extension contracts](agent-interfaces.md#agent-solid-boundaries-2026-11-30)
cover protocol strategy injection, reviewed-tool policy, prompt/history isolation,
shared worker execution and use-case factory injection. `OpenaiClient` retains its
public construction/settings API while delegating provider formats to narrow protocol
implementations. The dependency overview diagram is unchanged because all extracted
classes stay inside their existing architectural layers.

## Calendar integration

`AppBuilder` supplies `TaskCalendarDataAccess`, which implements the retained
`EventDataAccessInterface` over the same `SqliteTaskDAO` used by My day and agent
tools. The Calendar create/list/delete interactors and adapters remain in place.
`Event` is now a display projection, with whole-hour local time, completion state,
and optional unscheduled/date-only flags; it is not an independent live record.

The presenter dispatches Calendar updates to the Swing event thread. Task view
model notifications trigger calendar reloads; calendar creation/deletion reloads
My day. Calendar completion uses the existing Todo controller. A refresh queued
during a worker operation runs afterward instead of being lost.

Schema version 6 imports legacy `calendar_event` rows into `task` once, preserving
existing task IDs and retaining the original table as an archive. Calendar dates
resolve in the workspace system zone, matching task deadlines. The projection
uses a deadline first, then planned start or finish, and keeps undated tasks in
All to dos.

## Durable workspace boundaries

- `UserProfile` describes local profile state. `ProfileInteractor` validates it;
  `ProfileController` replaces the displayed profile only after `ProfileDataAccess`
  succeeds. `SqliteProfileDAO` implements the port. Clearing a profile cannot delete
  study data because the profile port has no note/task operations.
- `PreferenceInteractor` validates allowed values and supplies defaults for absent
  or obsolete preferences. `SqlitePreferenceDAO` stores them; views use a controller.
- `Task` holds nullable UTC timestamps and completion-timing rules. Creation captures
  an injected clock once. `TaskDetailsInteractor` depends on the narrow date/completion
  port, independently of add/list/delete. SQLite mutations preserve unrelated fields
  and order. Sort strategies belong to presentation adapters, not Swing listeners.
- `FolderSnapshot` owns hierarchy queries and naming rules. `FolderInteractor`
  validates commands against `FolderDataAccess`; `FolderController` caches committed
  snapshots. `SqliteFolderDAO` uses foreign-key cascades for subtree/membership cleanup.
  The old view-owned `WorkspaceSession` is removed.
- `SqliteNoteDAO.saveInFolder` commits the note, tags and optional membership together.
  A bad destination rolls back the entire new note. Deletes cascade to membership
  rows, never from a folder back to note content.

`AppBuilder` injects all concrete adapters. None of these domain/use-case classes
imports Swing or JDBC. Folder/profile commands use synchronous return/exception
boundaries; existing note/task commands retain presenters and view models. Small
local SQLite operations still run synchronously and may pause during a storage lock;
worker-based storage dispatch remains an explicit responsiveness improvement.

## Class-level example: Agent configuration

Previously, `SettingsController` imported `OpenaiClient` and `AppSettings` directly.
The controller now depends on `AgentSettingsInputBoundary`. The interactor depends
on `ModelConfiguration` and `AgentSettingsDataAccess`, both owned by the use-case
layer. `OpenaiClient` and `AppSettings` implement those ports. `AppBuilder` wires them.

```mermaid
classDiagram
    class SettingsController
    class AgentSettingsInputBoundary {
        <<interface>>
        +getApiKey() String
        +getBaseUrl() String
        +getDefaultModel() String
        +save(apiKey, baseUrl)
    }
    class AgentSettingsInteractor
    class ModelConfiguration {
        <<interface>>
        +getApiKey() String
        +getBaseUrl() String
        +setApiKey(value)
        +setBaseUrl(value)
    }
    class AgentSettingsDataAccess {
        <<interface>>
        +save(apiKey, baseUrl)
    }
    class OpenaiClient
    class AppSettings
    SettingsController --> AgentSettingsInputBoundary
    AgentSettingsInteractor ..|> AgentSettingsInputBoundary
    AgentSettingsInteractor --> ModelConfiguration
    AgentSettingsInteractor --> AgentSettingsDataAccess
    OpenaiClient ..|> ModelConfiguration
    AppSettings ..|> AgentSettingsDataAccess
```

A save first normalizes input and persists it. Only after storage succeeds does it
change the active connection. A write failure propagates to the dialog and leaves
active credentials unchanged. This is verified with a failing store and a fake
connection, and with the existing real-file persistence tests.

The settings API intentionally retains its synchronous return/exception contract.
It does not invent an unused presenter just to increase the class count. Moving
local settings I/O off the Swing thread remains a responsiveness improvement.
Local profile and preference boundaries use the same synchronous result/exception
convention. They are separate from Agent credentials and do not implement authentication.

## Sequence example: saving a note (UC-N)

```mermaid
sequenceDiagram
    actor Student
    participant View as NotesPanel
    participant Controller as NotesController
    participant UC as CreateNoteInteractor
    participant Store as NoteDataAccessInterface / SqliteNoteDAO
    participant Presenter as NotesPresenter
    participant Model as NotesViewModel
    Student->>View: Enter title/content/tags and Save
    View->>Controller: createNote(title, markdown, tags)
    Controller->>UC: execute(input)
    UC->>UC: Validate input
    alt Invalid input
        UC->>Presenter: prepareFailView(message)
    else Valid input
        UC->>UC: Create Note
        UC->>Store: save(note)
        alt Durable save succeeds
            Store-->>UC: Return after commit
            UC->>Presenter: prepareSuccessView(output)
        else Storage fails
            Store-->>UC: Throw storage exception
            UC->>Presenter: prepareFailView(message)
        end
    end
    Presenter->>Model: Publish saved note or error
    Model-->>View: Property change
    View-->>Student: Show saved result, or keep draft and show error
```

The picture shows object calls. At compile time, the interactor names the output
boundary and data-access interface, not their concrete presenter/DAO classes.
Editing uses the corresponding update use case with the same direction of dependencies.

## Sequence example: reviewed Agent creation (UC-A)

![Reviewed creation sequence](diagrams/agent-creation.svg)

```mermaid
sequenceDiagram
    actor Student
    participant View as AgentPanel / NotesAgentPanel
    participant UC as AgentInteractor
    participant Model as OpenAiGateway / OpenaiClient
    participant Review as AgentCreationReview / ChatCreationReview
    participant Tools as AgentToolRegistry / AgentToolDispatcher
    participant Feature as Todo or Notes use case
    Student->>View: Request a new task or note
    View->>UC: execute(input with review callback), on worker
    UC->>Model: Request answer/tool call
    Model-->>UC: add_task or create_note draft
    UC->>Review: review(call)
    Review-->>Student: Show editable card on Swing event thread
    alt Student confirms edited fields
        Student->>Review: Confirm and create
        Review-->>UC: Approved call
        UC->>Tools: execute(approved call)
        Tools->>Feature: Execute feature-owned creation
        Feature-->>Tools: Success after save, or failure
        Tools-->>UC: Actual result
        UC->>Review: completed(result)
        Review-->>Student: Show actual outcome
    else Student discards or hides unconfirmed draft
        Student->>Review: Discard or close
        Review-->>UC: No approved call
        Note over UC,Feature: No creation operation runs
    end
```

The worker waits for review; the Swing event thread remains available for editing
and confirmation. The feature use case remains responsible for durable creation.
Task titles and deadlines are saved in one Todo operation. The frontend callback
refreshes the list; it no longer owns task timing or writes a second piece of metadata.

## SOLID: concrete examples and limits

| Principle | Evidence in this code | Why it helps | Limitation to acknowledge |
| --- | --- | --- | --- |
| Dependency inversion | `AgentInteractor` receives `OpenAiGateway`, `AgentDataAccessInterface`, and `AgentToolRegistry`; Agent settings now also use ports. | Tests can replace API/storage with controlled implementations without changing use-case logic. | Startup assembly still intentionally knows concrete types. |
| Single responsibility | Note/task interactors coordinate individual operations; DAOs own SQL; presenters own view-model output; views own widget behavior. | Changing SQL does not require moving validation or UI rendering into the DAO. | `NotesPanel` and `OpenaiClient` remain large and can be split further. |
| Open/closed | `AgentToolDispatcher` indexes `AgentToolExecutor` implementations by name. | A normal new tool can be registered without changing the dispatch algorithm. | Reviewed creation is selected by the injected `AgentToolPolicy`; additional tool types still need registration, validation, and a suitable review UI. |
| Interface segregation | Separate task/note/weather/model ports; configuration persistence exposes only `save`. | A model client does not need to implement unrelated note or weather storage operations. | Some module interfaces group CRUD operations; split further only if actual clients need it. |

For the presentation, explain dependency inversion and single responsibility in
full using one real request. Add open/closed as the extensibility example; do not
claim the whole program is perfectly closed to modification.

## Design patterns actually present

### Command-style tool handlers and registry

`AgentToolCall` carries an operation name and arguments. An `AgentToolExecutor`
encapsulates a handler. `AgentToolDispatcher` finds and invokes the matching handler;
`CreateNoteTool`, `UpdateNoteTool`, and the Todo adapters translate the call to normal
use cases. Duplicate names and unknown calls have explicit error behavior.

This is a Command-style dispatch design, not an undo/redo system. It is more than
renaming a controller: the assistant can select a named operation at runtime without
knowing its concrete handler. `AgentToolDispatcherTest` and `NotesToolsTest` exercise
routing, failures, and feature invocation. Confirm with the course's starter code
and lecture material before claiming this pattern is new to the course.

### Observer-style view-model updates

View models publish property changes; Swing views listen and refresh. Presenters do
not hold concrete panels. This separates output preparation from widget rendering.
Some of this design may come from the course starter; do not claim it as a new
pattern solely for the rubric's beyond-starter requirement.

### Adapters and replaceable providers

Concrete SQL and HTTP clients implement inward-facing ports. A fake provider in a
test and a real provider in production can be selected by assembly. This is the
Adapter role at the external boundary, with dependency injection controlling the
selection. It demonstrates substitutability; it does not imply every provider has
identical network capabilities or failure modes.

## A concrete extension: assistant weather lookup

This is a proposed extension, not an already registered tool:

1. The Weather owner exposes the existing weather input boundary to assembly.
2. A `WeatherLookupTool` implements `AgentToolExecutor`, validates tool arguments,
   calls the Weather use case, and captures its result through an output boundary.
3. `AppBuilder` adds the handler to the dispatcher list.
4. Add tests for tool arguments, unavailable forecasts, successful output, and
   dispatch. Use a fake weather provider; do not make unit tests depend on live keys.
5. `AgentToolDispatcher` and `AgentInteractor` require no weather-specific dispatch
   branch because this is a read operation, not a newly reviewed creation type.

The Weather use case and client remain owned by zangkai233. No SQL/HTTP calls belong
in the new tool or the Agent interactor. This illustrates an extension with a small,
explicit integration point rather than promising that every feature can be added
without any existing-code change.

## Remaining architectural debt and owner handoff

| Area | Current limitation | Next step / owner |
| --- | --- | --- |
| Folder hierarchy | Drag-and-drop reparenting and Move up one level use the folder boundary to enforce cycle and destination-name rules before saving. | Verify nested moves and destination conflicts through the folder use case. |
| Task timing | UTC instants persist; `Task` classifies completion timing. | Reminder scheduling and cross-time-zone profile support remain future work. |
| Profile | Local profile and preference lifecycle persists; authenticated accounts do not exist. | Keep the local workspace distinction clear; multi-user isolation would be a separate feature. |
| Calendar | Calendar and My day share `SqliteTaskDAO` through `TaskCalendarDataAccess`; both use the workspace zone. | wzutoro: review and demonstrate the integration; editing, recurrence and reminders remain future scope. |
| Threading | Calendar, Agent and Weather calls use workers; several local note/task/settings operations remain synchronous. | Respective owners: introduce consistent background execution and EDT publication if I/O latency grows. |
| Provider protocols | `OpenaiClient` delegates provider-specific request and response formats to protocol strategies while owning shared transport and streaming. | New strategies should preserve the shared error and streaming contracts. |
| Tool contracts | Some Agent boundaries carry JSON strings, and creation policy names particular tools. | ChuanBuJianRi: consider typed tool arguments/capabilities if tool diversity grows; avoid claiming provider-neutral domain semantics are complete. |

These are openly recorded tradeoffs. Passing dependency tests does not erase them.
The Calendar integration extends existing use cases, uses a shared task store with a version-6 legacy calendar migration, and preserves the assigned story owner.

## Presentation path

1. Show the dependency overview and identify the composition root and inward ports.
2. Trace UC-N from a click to validation, durable save, presenter, and UI update.
3. Trace UC-A and explain why confirmation happens before feature creation.
4. Show the settings before/after dependency and failed-save regression test.
5. Explain two SOLID examples, Command-style dispatch, and the proposed weather extension.
6. State the remaining debt and what each owner will implement next.

Tool references: [ArchUnit user guide](https://www.archunit.org/userguide/html/000_Index.html).
The diagrams' Mermaid sources are embedded above; the SVGs are local presentation
exports and contain no personal notes, keys, or database contents.
