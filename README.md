# StudyDesk

StudyDesk brings study notes, task planning, calendar events, weather forecasts, and an AI assistant into one Java Swing desktop workspace.

[User Stories](#user-stories-and-mvp) · [Features](#current-features) · [Using StudyDesk](#using-studydesk) · [How to Run](#how-to-run) · [Architecture](#architecture-overview) · [Documentation](#further-documentation)

Link to our presentation: https://docs.google.com/presentation/d/1qbwGuZ6zAH6uWh0wYm6jwdFHJf-L9Dh_/edit?usp=sharing&ouid=106624203111872427136&rtpof=true&sd=true

## Team Information

- **Course:** CSC207H1F 20269 — Software Design
- **Tutorial / group:** TUT0201, Group 05 — BA2210 Project Groups
- **Project name:** StudyDesk

### Team Members

| Team member | GitHub username | Module |
| --- | --- | --- |
| Brian Zu | `Friedforks` | Notes |
| Heyuan Liu | `yaakov-lio` | Todo |
| Yiyang Gao | `ChuanBuJianRi` | Agent |
| Zang Kai | `zangkai233` | Weather |
| Weichun Zhang | `wzutoro` | Calendar |

## Project Description

### Domain

**Student productivity and education.**

StudyDesk helps students keep their study material and daily plans in one desktop workspace. A student can write and organize Markdown notes, maintain a task checklist, view dated to dos on the calendar, and view a location's weather forecast. An assistant can answer questions about study material and propose new notes or tasks. The student can edit and confirm a proposed creation before it is saved.

The main workspace contains **My day**, **Notes**, and **Calendar**. Weather is available from the header and an animated forecast in the lower-left sidebar, and the assistant opens on demand. Notes, tasks, and assistant memories are stored in a shared local SQLite database. Saved records remain available after restarting the application. This is a single local workspace; the profile records a name and location rather than providing account authentication or cloud synchronization.

### User Stories and MVP

| Feature | Lead | User Story | MVP Use Case |
| --- | --- | --- | --- |
| AI assistant | Yiyang Gao | As a student, I want to ask questions, summarize or rewrite notes, and review new note or task drafts before creating them, so that I can understand material and control what gets saved. | Discuss study material and review creation drafts |
| Tasks | Heyuan Liu | As a student, I want to set deadlines and priorities for my study tasks and track their progress, so that I know what to work on next and can pick up where I left off. | Maintain a study checklist |
| Notes | Brian Zu | As a student, I want to write and preview Markdown and LaTeX notes, organize them with folders and tags, and search my material, so that I can keep course material organized and easy to find. | Save and retrieve a study note |
| Weather | Kai Zang | As a student, I want to compare up to seven days of forecasts for my chosen or saved location, so that I can plan my commute and outdoor activities. | Check a seven-day forecast |
| Calendar | Weichun Zhang | As a student, I want to plan tasks by date and view my agenda, with changes shared across My day, so that I can plan my study time across days and weeks. | View and update dated study tasks |

The [product specification](docs/specification.md) describes the full user stories and acceptance scenarios.

### Current Features

| Area | What the current application supports |
| --- | --- |
| **My day** | Create, rename, complete, reopen, and delete tasks. Search by title/tag and filter by status or date. Sort by creation time, title, deadline, or priority, with unfinished tasks first. |
| **Task details** | Set a deadline, planned start/finish, estimated duration, priority, tags, and notes. Record actual start and completion times. Save changes locally and restore them after restart. |
| **Notes** | Write Markdown with LaTeX preview, insert local images, review assistant changes, organize nested folders, and search or filter by tags. Unsaved edits are guarded when changing notes/folders or closing the workspace. |
| **Calendar** | View the same to dos as My day by month or date. Add, complete, reopen, and delete shared tasks; undated tasks remain in All to dos. Time selection uses whole-hour wheels. |
| **Weather** | Search by city, optional province/state, and country. Display up to seven available daily forecasts with average temperatures in Celsius and conditions. Use a saved profile location from the header. |
| **AI assistant** | Stream answers; read and manage notes/tasks through tools; review editable drafts before creating a note/task. The note assistant also offers Summarize, Rewrite, Generate tags, Continue, Explain, and selection quoting. |
| **Workspace settings** | Save a local profile/location, guest onboarding choice, task/note sort preferences, task status filter, and last selected page. Configure the model API key and base URL in the settings dialog. |

The core Notes, Todo, and Calendar workflows work without network access or model assets. Assistant conversations require both the downloaded local-search assets and a configured remote model service. Weather requires its own service credentials and network access.

## Using StudyDesk

### Plan work in My day

Add a task with a title and an optional due date. Date controls open scroll wheels for year, month, day, and a 24-hour whole hour; no date strings need to be typed. Choose **End of day** for a date-only deadline or **Clear** to remove it. Estimated durations use days and hours. Open **Details** to set its planned start and finish, estimated duration, priority, tags, and notes. Choose **Start** when work begins, mark it complete when finished, or reopen it if more work is needed. The task list shows the time remaining until its deadline or planned finish.

Search by title or tag, filter by status or date, and choose a sort order to find the next task. Unfinished tasks appear first. Tasks and their planning details are saved locally and remain available after restarting the application. Deletion asks for confirmation; cancelling keeps the task.

### Write and organize notes

Open **Notes**, choose a folder, and select **New note**. This creates an empty **Untitled note** in that folder. Edit its title and Markdown content, add tags, and choose **Save** to keep the changes.

- **Preview** displays formatted Markdown, tables, task lists, links, and LaTeX equations beside the source.
- **Images → Insert image** or dragging an image into the editor inserts a link and opens the preview. Images remain at their original file locations.
- Nested folders organize material by course and topic. Drag notes into folders or move a folder and its contents into another folder. Invalid moves, including moving a folder into itself or a descendant, are rejected.
- Search checks note titles and content; tag filters and sorting narrow the results.
- When the assistant edits a note, the **Changes** tab shows added and removed lines.

Switching notes or folders, creating another note, or closing the workspace with unsaved edits offers **Save**, **Discard**, or **Cancel**. Failed saves keep the draft available for retry. If an assistant update arrives while the editor has unsaved changes, the editor preserves the local text and shows a conflict message.

### Ask the study assistant

Open the workspace assistant for general study questions or the note assistant for help with the current note. The note assistant provides **Summarize**, **Rewrite**, **Generate tags**, **Continue**, and **Explain**. Select a passage in the editor or preview and choose **More → Quote selection to assistant** to include it in a question.

Both assistant windows have a roomy conversation area and a multiline composer. Use **Add images**, paste a screenshot, or drop PNG/JPG files into the input; preview or remove attachments before sending. **Enter** adds a line, and **⌘/Ctrl + Enter** sends. The model picker includes provider icons. Reasoning is fixed to **Medium**, with **Fast** requested for supported models and a standard-speed retry if the endpoint explicitly rejects that setting. See the [assistant guide](docs/user-guide.md#assistant-images-and-defaults) for image limits and provider details.

Replies stream into the conversation. The assistant retrieves relevant saved memories and can use tools to read and manage notes and tasks. Both assistant panels require the local-search assets and a configured model connection described in [How to Run](#how-to-run).

When the assistant proposes a new note or task:

1. An editable draft appears in the conversation.
2. Review its content and, for tasks, the proposed deadline.
3. Choose **Confirm & create** to save it or **Discard** to cancel.

Only confirmed creation drafts are saved. Updating an existing note uses the note-update tool without a creation-review card. A successful tool change remains saved even if a later model response or memory-save operation fails.

### View your to dos on the calendar

**Calendar** and **My day** use the same tasks. Choose **Add to do** in Calendar to create a task in both views. Tasks appear on their deadline date, or their planned start/finish date when no deadline is set. **All to dos** includes undated tasks. The month cells show titles and counts; click a day for its agenda, or hover for complete titles and times.

Choose the date and a whole hour with the scroll wheels. Applying a selection uses `HH:00`; no date/time string needs to be typed. Complete, reopen, or delete a task in Calendar and the same task changes in My day. A deletion confirmation names both views. Changes in My day and assistant-created tasks refresh Calendar automatically.

On the first launch after this update, schema version 6 imports existing calendar Events into the task store once, rounding their minutes down to the same hour. Existing tasks remain intact, and the original event table is retained as an archive. Recurrence and reminders are not implemented.

### Check the weather

Open Weather from the workspace header or the lower-left sidebar. The sidebar uses looping GIFs for sunny, cloudy, rainy, snowy, and stormy forecasts at the saved location. It checks the forecast date in that location's time zone, refreshes every 30 minutes while the workspace is open, and shows a neutral status when today's data is unavailable. Enter a city, an optional province/state, and a country, or reuse the location saved in the local profile. Choose **Show 7-day forecast** to view up to seven available daily forecasts, ordered by date, with average temperatures in Celsius and weather conditions.

Weather requires Xweather credentials and network access. The panel reports invalid locations, missing credentials, and failed requests. Forecast temperatures are daily averages; the provider may return fewer than seven days.

### Personalize the workspace

Save a name and location through the user menu, or choose **Continue as guest** during onboarding. The application remembers the profile, guest choice, task and note sort preferences, task status filter, and last selected page. Model connection settings are available under **User settings → AI connection settings**.

The profile belongs to the local workspace. Clearing it keeps existing notes and tasks. Detailed controls and examples are in the [user guide](docs/user-guide.md).

## Module Responsibilities

Each module lead covers the feature's use cases, controller/presenter, and view integration. Shared interfaces and views connect the modules; assistant tools reuse the Notes and Todo use cases for validation and persistence.

| Module | Lead | Main implementation |
| --- | --- | --- |
| Agent | Yiyang Gao (`ChuanBuJianRi`) | `AgentInteractor`, model protocol adapters, `AgentController`, `AgentPresenter`, assistant panels, and creation review cards |
| Todo | Heyuan Liu (`yaakov-lio`) | Task interactors, `TodoController`, `TodoPresenter`, `TodoPanel`, task details, and SQLite task storage |
| Notes | Brian Zu (`Friedforks`) | Note interactors, `NotesController`, `NotesPresenter`, `NotesPanel`, and SQLite note storage |
| Weather | Zang Kai (`zangkai233`) | `GetWeatherInteractor`, `WeatherController`, `WeatherPresenter`, `WeatherPanel`, and the Xweather client |
| Calendar | Weichun Zhang (`wzutoro`) | Calendar interactors, `CalendarController`, `CalendarPresenter`, `CalendarPanel`, and the shared SQLite task store |

## Entities

The main domain objects represent tasks, notes, calendar events, assistant memories, and weather forecasts. Their fields and methods correspond to the current Java implementation.

### Task

Represents a study item and its completion state.

- **Instance variables:** `id: String`, `title: String`, `completed: boolean`, `createdAt: Instant`, `dueAt: Instant`, `completedAt: Instant`, `startedAt: Instant`, `details: TaskDetails`.
- **Relevant methods:** `getId()`, `getTitle()`, `isCompleted()`, timestamp accessors, `getDetails()`, `withTitle(...)`, `withDueAt(...)`, `withStartedAt(...)`, `withDetails(...)`, `withCompletion(...)`, and `completionTiming()`.
- Changes produce new task values. `completionTiming()` classifies completion relative to the deadline. Unknown historical timestamps remain absent.

### Note

Represents a saved Markdown document.

- **Instance variables:** `id: String`, `title: String`, `markdown: String`, `tags: List<String>`, `createdAt: Instant`, `updatedAt: Instant`.
- **Relevant methods:** `getId()`, `getTitle()`, `getMarkdown()`, `getTags()`, `getCreatedAt()`, and `getUpdatedAt()`.
- The constructor normalizes absent content and copies the tag list. Use cases validate and coordinate creation and updates.

### Event

Represents an item in the calendar agenda.

- **Instance variables:** `id: String`, `title: String`, `time: String`.
- **Relevant methods:** validating constructor, `getId()`, `getTitle()`, `getTime()`, and `getDateTime(): LocalDateTime`.
- Requires a nonblank title and a valid local date/time, stored as `uuuu-MM-dd'T'HH:mm`. Supported years are 0001–9999. No time-zone conversion is performed.

### Memory

Represents text stored for assistant retrieval.

- **Instance variables:** `id: String`, `content: String`, `source: String`.
- **Relevant methods:** `getId()`, `getContent()`, and `getSource()`.
- Vector generation and similarity search belong to the data-access implementation, not the entity.

### WeatherReport

Represents the forecast for a location on one date.

- **Instance variables:** `city: String`, `date: LocalDate`, `temperature: double`, `condition: String`, `conditionCode: ConditionCode`, `locationZone: ZoneId`.
- **Relevant methods:** `getCity()`, `getDate()`, `getTemperature()`, `getCondition()`, `getConditionCode()`, and `getLocationZone()`.
- Temperature is expressed in Celsius; the condition code supports presentation of the forecast.

### Supporting domain objects

| Object | Instance variables | Relevant methods |
| --- | --- | --- |
| `NoteFolder` | `id`, `name`, `parent` | `getId()`, `getName()`, `getParent()` |
| `UserProfile` | `name`, `city`, `region`, `country` | Field accessors, `empty()`, `isEmpty()` |
| `TaskDetails` | `plannedStart`, `plannedEnd`, `estimateMinutes`, `priority`, `tags`, `notes` | Field accessors, `empty()`, `withEstimatedEnd()`, `hasTag(...)` |
| `TaskDate` | `date`, `dateTime` | `parse(...)`, `parseDeadline(...)`, `getDate()`, `hasTime()`, `asStart()`, `asEnd()`, `toDeadline(...)`, `plusMinutes(...)` |

## API Usage

### Chat-model APIs

**Documentation:** [OpenAI Chat Completions](https://developers.openai.com/api/reference/resources/chat), [Gemini API](https://ai.google.dev/gemini-api/docs), and [Claude Messages API](https://platform.claude.com/docs/en/api/messages).

**How they are used:** `OpenaiClient` sends study questions and conversation context to the configured service. Protocol adapters handle the OpenAI-compatible, Gemini, and Claude formats. The application streams replies and processes supported tool calls through the existing Notes and Todo use cases. DeepSeek can use the OpenAI-compatible adapter.

**Call status:** A successful live call to a configured chat endpoint is recorded in the development notes. The exact provider/model is not identified in that record, so it is not evidence that every supported provider was tested live. The latest automated verification uses local HTTP fixtures for all three protocol formats.

| Adapter | Model selection in the current code | Verification recorded |
| --- | --- | --- |
| `OpenAiProtocol` | Default for model IDs without another registered prefix; also used for `deepseek-` with provider-specific options | Local HTTP fixture tests; the earlier generic live-endpoint record does not identify a provider. |
| `GeminiProtocol` | Model IDs beginning with `gemini-` | Local HTTP fixture tests; separate live-provider success is not recorded. |
| `ClaudeProtocol` | Model IDs beginning with `claude-` | Local HTTP fixture tests; separate live-provider success is not recorded. |

The application uses one active base URL/API key pair. The selected model must be available through that endpoint; changing the model name alone does not configure a different provider account. See [verification evidence](docs/quality.md) and [protocol implementations](src/main/java/data_access/agent).

### Xweather Weather API

**Documentation:** [Forecast endpoint](https://www.xweather.com/docs/weather-api/endpoints/forecasts).

**How it is used:** `XweatherWeatherClient` retrieves a location's forecast. `GetWeatherInteractor` supplies up to seven days to the presenter, and the Weather panel displays dates, average temperatures, and conditions.

**Call status:** The client is wired into the desktop application and covered by local HTTP fixture tests. The current verification record does not establish a successful live Xweather call. A valid configured provider connection is needed for a live forecast.

SQLite provides persistence. ONNX Runtime and the tokenizer run multilingual E5 locally; sqlite-vec searches the resulting memory vectors. These local dependencies are separate from the external chat and weather APIs. Credentials are kept outside version control.

## Design Diagrams

The application separates entities, use cases, interface adapters, data-access implementations, and Swing views. `AppBuilder` constructs and connects the concrete implementations. Use cases depend on interfaces rather than JDBC, HTTP, or Swing classes.

### Architecture Overview

![StudyDesk architecture with presentation, application, infrastructure, and domain layers](docs/diagrams/architecture-overview.svg)

Arrows point toward source-code dependencies. The diagram emphasizes the main layer relationships; `AppBuilder` assembles the implementations shown below it. Views also use selected use-case DTOs and domain values, and interface adapters use domain values. Presenters update view models, whose listeners refresh the Swing components. SQL and HTTP implementations remain in `data_access`.

| Design decision | Where it appears in the code |
| --- | --- |
| Dependency inversion | Use cases receive interfaces such as `NoteDataAccessInterface`, `EventDataAccessInterface`, `OpenAiGateway`, and output boundaries. `AppBuilder` supplies implementations. |
| Provider strategies | `ModelProtocolRegistry` selects `OpenAiProtocol`, `GeminiProtocol`, or `ClaudeProtocol`; `OpenaiClient` owns HTTP communication. |
| Command-style tool dispatch | `AgentToolDispatcher` registers tool executors that invoke existing feature use cases. |
| Observer updates | Presenters publish changes to view models using property-change notifications; views listen for updates. |
| Background execution | Agent, Weather, and Calendar operations use workers. Some local note/task/settings operations remain synchronous. |

### UML Class Diagram

The Calendar creation path below uses a fixed grid to separate presentation classes, application boundaries, the shared task-store bridge, and the calendar display entity. Solid arrows show dependencies; dashed arrows with hollow triangles show interface implementations. Additional class and dependency diagrams, SOLID discussion, and design-pattern examples are in the [architecture guide](docs/architecture.md).

![Calendar class diagram showing controllers, boundaries, the interactor, presenter, and SQLite storage](docs/diagrams/calendar-classes.svg)

### Calendar To-do Creation Sequence

This sequence shows how a calendar to do is validated, saved to the shared task store, and displayed. The [architecture guide](docs/architecture.md) also includes saving a note and reviewing an assistant creation draft. The three diagrams use editable SVG source in [`docs/diagrams`](docs/diagrams), with a fixed layout and shared colors so they render consistently in the README.

![Calendar to-do creation sequence with success, validation failure, and storage failure branches](docs/diagrams/calendar-create-sequence.svg)

## How to Run

### Project Structure

```text
src/main/java/
  app/                  Application entry point and dependency assembly
  entity/               Domain entities and value objects
  use_case/             Interactors and their input/output/data-access boundaries
  interface_adapter/    Controllers, presenters, view models, and tool adapters
  data_access/          SQLite persistence and external service implementations
  view/                 Swing screens, dialogs, and rendering components
src/main/resources/     Application assets and location data
src/test/java/          JUnit, integration, UI interaction, and architecture tests
database/               Java asset downloader and database documentation
  local-search/         Downloaded model, tokenizer, extension, and caches (ignored)
data/                   Runtime SQLite file and model connection settings (ignored)
docs/                   Detailed specifications, diagrams, and verification records
pom.xml                 Maven dependencies and build configuration
```

`data/` holds locally created runtime data. `database/` holds setup tooling, documentation, and downloaded search assets. The application uses one shared SQLite database across modules.

### Requirements

- JDK 11 or later.
- Maven 3.9 or later, or the Maven installation bundled with an IDE.
- Network access and valid service credentials for live assistant/weather requests.
- Local model assets before using either assistant panel. Every assistant request reads semantic memory first. No Python or database server is required for application setup or runtime.

Run commands from the repository root.

### 1. Start the application

```sh
mvn -q compile exec:java
```

Alternatively, run `app.Main` in an IDE with the repository root as the working directory. The application creates or upgrades `data/notes.db` automatically. You can use Notes, Todo, and Calendar without credentials or local search assets.

### 2. Download local search assets for the assistant

```sh
java database/SetupLocalSearch.java
```

This downloads approximately 135 MB of model/tokenizer files plus the SQLite extension, with pinned checksums. Assets are stored in `database/local-search/` and excluded from Git. The downloader supports macOS arm64, Windows x64, Linux x64, and Linux arm64. The native stack has been exercised on macOS arm64. See the [database guide](database/README.md) for platform limits and custom paths.

### 3. Configure external services locally

| Feature | Local configuration |
| --- | --- |
| AI assistant | Open **User settings → AI connection settings**, then enter your provider's API key and base URL. You can also configure `OPENAI_API_KEY` and `OPENAI_BASE_URL` through environment variables or a local `.env` file. `OPENAI_ADAPTER_KEY` is a supported key alias. |
| Weather | Set your own `XWEATHER_CLIENT_ID` and `XWEATHER_CLIENT_SECRET` as environment variables. A combined credential can also be configured locally with `xweatherapi` in `.env`. |

Keep credential values in your local settings or environment and out of slides, screenshots, and Git. Nonblank assistant connection settings saved in `data/settings.properties` take precedence at startup. Otherwise, environment variables take precedence over `.env`. See the [user guide](docs/user-guide.md) for setup details.

### 4. Run checks

```sh
mvn -Djava.awt.headless=true clean verify
```

After downloading the local search assets, include the real model and native extension tests:

```sh
mvn -Djava.awt.headless=true -DlocalSearchTests=true clean verify
```

The **2026-12-06 local run** on `main` at [`26bd053`](https://github.com/ChuanBuJianRi/CSC207_final_project/commit/26bd053dabdc54accfe8a1126878b1d79757243b) used the standard headless command after the Checkstyle cleanup was merged. Of **441 tests**, **434 passed** (including **8 architecture checks**), **7 optional local-search tests were skipped**, and there were **0 failures or errors**. Checkstyle reported **0 errors and 0 warnings**.

The earlier **2026-12-03 working-tree run** enabled local search and passed **437 tests** with no failures, errors, or skips. See the [verification records](docs/quality.md) for the configuration and scope of each run.

### Data and Configuration

| Item | Current location or behavior |
| --- | --- |
| Shared database | `data/notes.db`, overridden by `SQLITE_DB_PATH`, then `NOTES_DB_PATH`. Schema version 6 stores notes, tags, tasks, memories, folders, profile, and preferences. Calendar uses the shared task table. The old event table is retained as an archive. |
| Model connection settings | `data/settings.properties`; contains the API key and base URL saved through the GUI. |
| Search assets | `database/local-search`, overridden by `LOCAL_SEARCH_DIR`. |
| Assistant memory | User messages and final replies are saved as text and vectors. Retrieval returns up to five relevant memories. The displayed chat transcript is not restored from this store. |
| Note retrieval | Notes remain in their own authoritative tables and are accessed through Notes tools. Saving a note does not automatically put its body into the semantic memory index. |
| Calendar time | Shows shared task deadlines in the local time zone. Without a deadline, Calendar uses the planned start, then the planned finish. |
| Task time | Deadlines and actual timestamps use UTC instants; planned start/finish preserve local calendar values. |

## Current Limitations

- Saved notes, tasks, profile data, and preferences are local. The profile is not an authenticated account.
- Images in notes refer to their original files. Moving an image can break its link.
- Unsaved drafts and visible chat transcripts are not recovered after a restart.
- Calendar displays task times in local time. Task deadlines are stored as UTC instants.
- Live model/weather availability depends on the configured provider. Fixture tests do not prove live service availability.
- The latest verification covers automated behavior and offscreen Calendar rendering. Native desktop demonstration and live API verification are tracked separately in the [quality report](docs/quality.md).
- Reminders, recurring or all-day events, calendar event editing, authenticated accounts, and cloud synchronization are not implemented.

## Further Documentation

- [Team contract](TeamContract.md)
- [Product specification and acceptance scenarios](docs/specification.md)
- [Architecture, diagrams, SOLID, and design patterns](docs/architecture.md)
- [User guide and configuration](docs/user-guide.md)
- [Shared data-access contracts](docs/data-access.md)
- [Database setup, schema, and backups](database/README.md)
- [Agent tools and module interfaces](docs/agent-tools.md)
- [Quality results and review process](docs/quality.md)
