# StudyDesk

A Java 11 Swing desktop note-taking and task assistant with a blue-and-white FlatLaf workspace.
Primary navigation contains **My day** and **Notes**. Weather lives in the top-right
header, profile/settings are under the user icon, and the assistant opens from the
bottom-right **AI assistant** button.

## Product specification and team

**Domain:** student productivity and study support. The app helps students keep notes,
maintain a study checklist, and discuss their work with an assistant. Weather supports
daily planning; the calendar story is still awaiting full integration.

The module assignments below were confirmed by the project owner on 2026-11-28.
GitHub handles identify the five members; full names have not been supplied.

| Lead | User story | MVP use case | Status |
| --- | --- | --- | --- |
| ChuanBuJianRi | US-A: Get assistance while reviewing proposed note/task creation | UC-A: Review an assistant creation draft | Implemented |
| yaakov-lio | US-T: Maintain and recover a study checklist | UC-T: Maintain a study checklist | Task CRUD, persisted dates, completion/reopening and sorting implemented |
| Friedforks | US-N: Write, find, revise, and recover study notes | UC-N: Save and retrieve a study note | Saved note CRUD, nested folders and sorting implemented |
| zangkai233 | US-W: Check weather to plan daily activities | UC-W: Check a daily forecast | Implemented; live demo requires provider access |
| wzutoro | US-C: Organize important dates as events | UC-C: Maintain calendar events | Partial: use cases exist; desktop UI and durable storage pending |

Read the [formal user stories, use cases and acceptance scenarios](docs/specification.md).
The runnable MVP covers UC-A/T/N/W. UC-C remains a team MVP target; an assigned story
is not a completed contribution until its owner demonstrates the whole flow.

## Design and quality evidence

- [Architecture, class and sequence diagrams, SOLID, design patterns, and extension example](docs/architecture.md)
- [Quality commands, actual results, Checkstyle backlog, and review process](docs/quality.md)
- [Remaining persistence work and module responsibilities](docs/optimization.md)

`mvn -Djava.awt.headless=true clean verify` runs Checkstyle, unit/integration tests,
and architecture dependency rules. Checkstyle errors fail the build; existing style
warnings remain visible. A passing build does not mean there are no style warnings.
The prepared CI workflow will run this command on pull requests and main and retain
its reports once published. Hosted CI has not yet been verified for this change.

## Current functionality and limitations

The workspace now saves local profiles, locations, task dates, folder hierarchies,
note membership, sort preferences, task filters, and the last selected page in SQLite.
Choose **Continue as guest** to defer profile setup without a prompt on every restart;
use the user menu to create/edit a profile later. This is a single local workspace,
not an authenticated account system. Clearing the profile keeps notes and tasks.

Task sorting keeps unfinished tasks first, with newest, oldest, title A–Z, or due
soonest ordering within each group. Completing or reopening a task reorders it immediately. Notes offer recently
edited, newest created, and title A–Z. Unknown legacy task dates remain unavailable.
Images are Markdown links to their original local files; chat history and unsaved
drafts are not restored after restart. Calendar UI/storage and reminders remain
outside this iteration. See [workspace behavior and remaining work](docs/optimization.md).

Current modules:

- **Agent** — chat with OpenAI-, Gemini-, Claude- or DeepSeek-backed models.
  Responses stream in and are rendered as GitHub-flavored Markdown — tables,
  task lists, strikethrough, inserted text, autolinks, footnotes, images,
  clickable links — with LaTeX math (`$...$`, `$$...$$`, `\(...\)`,
  `\[...\]`). The agent can list, read, create, update and delete the user's
  notes and add, list, edit, complete, or delete Todo tasks through native tool calling.
  New task/note requests appear as editable chat drafts: change the fields, then choose
  **Confirm & create** or **Discard**. Only confirmed drafts are saved.
  Task drafts keep the name and deadline separate. The deadline is editable and
  saved atomically with the task; relative exam deadlines require a known
  exam date. Date-only deadlines default to 23:59 local time, shown before confirmation.
- **Todo** — add, edit, complete, reopen, and delete tasks saved locally in SQLite.
  Search by title or tag and use the status and date filters. Choose a saved sort order.
  Open **Details** to set the planned start and finish, estimate, deadline,
  priority, tags, or notes. Choose **Start** to record when work begins.
  The task list shows a countdown to its deadline or planned finish, and the
  details page shows the recorded start and completion times. Deletion asks for confirmation.
- **Notes** — Markdown notes with tags, search, and a split source/live
  preview.
- **Weather** — Xweather forecasts by location and date.

### Notes

The left library shows folders and notes together in one scrolling area. Open a
folder, then choose **New folder** or **New note** there. New note immediately saves
an empty **Untitled note** in that location and opens it for writing; edit its title
as needed. Search/tag filters clear when creating so the new note stays visible.
Each location lists only its direct subfolders and notes; the root does not repeat
notes filed elsewhere. Right-click a note to rename it or **Move up one level**.
Right-click a folder to rename it, or drag it onto another folder to move its whole
subtree. Moves reject same-name conflicts and moving into itself or a descendant.

Write Markdown in the editor. Use **Preview** to open the rendered HTML and
Changes pane below it; the editor starts with preview hidden. The preview renders GitHub-flavored Markdown
(tables, task lists, strikethrough, inserted text, autolinks, footnotes,
images, clickable links) and LaTeX math (`$...$`, `$$...$$`, `\(...\)`,
`\[...\]`). Use **Tags** to scroll through existing tags and select several by
clicking their checkboxes; click again to remove one, or type a new tag and choose
**Add**. Selection stays open until **Done** or clicking outside. The search field
searches title/body; the sidebar tag dropdown filters notes. Edits are saved explicitly
with the Save button. Switching notes/folders, creating another note, or closing the
workspace offers Save, Discard, or Cancel; a failed save keeps the draft open.

Insert PNG/JPEG/GIF files with **Images → Insert image** or drag them into the editor.
Insertion opens Preview automatically. Large images scale proportionally to the
preview width, including when the divider is resized. The Markdown still links to
the original file, so keep that file available after saving the note.

The Notes page also has an on-demand **Assistant** window, opened from the
**Assistant** button in the editor actions or the **AI assistant** footer button:

- Quick actions: **Summarize**, **Rewrite**, **Generate tags**, **Continue**,
  **Explain**.
- Free-form chat scoped to the open note; pick the model and effort in the
  pane. Replies stream in and are rendered as Markdown.
- Select text in the Markdown editor or rendered preview, then choose
  **More → Quote selection to assistant** to attach it to the next agent message.
- While the agent works, a pulsing **Agent is working on this note...** banner
  appears. The same banner shows for note-writing tool calls made from the
  assistant window.
- After the agent edits the note, the right pane gains a **Changes** tab with a
  GitHub-style line diff (green additions, red deletions). Switch back to
  **Preview** at any time to turn the diff view off.
- Agent edits do not overwrite unsaved editor content; the tab shows a warning
  and keeps your text.
- The bottom-right robot opens the assistant; its close (`×`) button hides it.
  **Preview** shows/hides the preview and changes pane.

### Weather

The Weather page queries Xweather daily forecasts by location and date.

In the project root, set the combined Xweather credential in the local `.env` file:

```dotenv
xweatherapi=<client_id>_<client_secret>
```

Start the app with the project root as the working directory. If both
`XWEATHER_CLIENT_ID` and `XWEATHER_CLIENT_SECRET` are set in the process
environment, the app uses that pair first.

Example location: `toronto,on,ca`

Enter a date in `YYYY-MM-DD` format within the available forecast.
The result displays average temperature in Celsius and weather conditions.
Historical weather is not implemented.

The weather use case is available to the Agent module through
`GetWeatherInputBoundary`. Agent tool integration is pending.

Do not commit credentials.

### Local data

Todo tasks, notes, and agent chat memories share one embedded SQLite database:

- Default path: `data/notes.db` (created on first run, gitignored).
- Override with `SQLITE_DB_PATH`; the existing `NOTES_DB_PATH` is a fallback.
- No database server or embedding API is needed. Semantic retrieval runs locally with sqlite-vec and multilingual E5.
- See `database/README.md` for the schema and reset instructions.

### Model configuration

Use **User settings → AI connection settings** in the top bar to enter the API key and base URL.
Saved values go to `data/settings.properties` (gitignored, written with
owner-only permissions) and take precedence over environment variables and
`.env` on the next start. The dialog also has a “Show key” toggle.

Alternatively, `OpenaiClient` reads the first nonblank value from the
environment or a `.env` file in the working directory:

- API key: `OPENAI_ADAPTER_KEY` or `OPENAI_API_KEY`.
- Base URL: `OPENAI_BASE_URL`, `SOL_MODEL_URL`, `OPUS_MODEL_URL`, or
  `GEMINI_MODEL_URL` (defaults to `https://api.openai.com/v1`).

The model dropdown is editable. Any model id that does not start with
`gemini-` or `claude-` uses the OpenAI-compatible protocol, which covers
DeepSeek (`deepseek-chat`) as well. Use `deepseek-chat` for notes tool calling;
`deepseek-reasoner` may not support tools.

### How to run

1. Install JDK 11+ and Maven 3.9+ (or use the Maven bundled with your IDE).
2. Configure the model API key and base URL as above.
3. Download local search assets once: `python3 database/setup_local_search.py` (Python 3.8+, about 135 MB for model/tokenizer).
4. Run quality checks and tests: `mvn -Djava.awt.headless=true clean verify`. Include real local search after asset setup with `mvn -Djava.awt.headless=true -DlocalSearchTests=true verify`.
5. Launch the app: `mvn -q compile exec:java`, or run `app.Main` from your IDE.

The `data/notes.db` file is created automatically; no manual schema setup is
required.

### Shared data access and bilingual retrieval

Both Agent panels share the same local semantic memory store and SQLite file as
Notes. `LOCAL_SEARCH_DIR` selects the model/extension directory (default
`database/local-search`). Embeddings are generated locally in Java and support
Chinese/English cross-language queries. Notes CRUD and Todo do not require the
model; chat generation still uses the configured remote API.

See [shared data-access interfaces](docs/data-access.md) for implemented module
contracts and proposed integration conventions. See [database setup](database/README.md)
for model installation, supported platforms, vector rebuilds, and configuration.
Downloaded assets and database files are gitignored; they are not included in the repository.


## Domain entities

| Entity | State | Relevant behavior |
| --- | --- | --- |
| `Task` | `id`, `title`, `completed` | Constructor and read accessors; task use cases validate and replace stored state. |
| `Note` | `id`, `title`, `markdown`, `tags`, `createdAt`, `updatedAt` | Constructor normalizes absent content/tags and copies the tag list; read accessors expose saved state. |
| `Memory` | `id`, `content`, `source` | Read accessors provide the text/source used for assistant retrieval. |
| `WeatherReport` | `city`, `date`, `temperature`, `condition` | Read accessors expose a forecast, with temperature in Celsius. |
| `Event` | `id`, `title`, `time` | Read accessors support the partial calendar use cases; not yet a complete desktop feature. |

## External API usage and verification

| Service | Purpose and documentation | Verified status |
| --- | --- | --- |
| Model API | Answer study questions and propose tool calls. [OpenAI-compatible chat API](https://platform.openai.com/docs/api-reference/chat), [Gemini](https://ai.google.dev/gemini-api/docs), and [Anthropic](https://docs.anthropic.com/en/api/messages) protocols are supported by the adapter. | Adapter behavior is tested with local HTTP fixtures. A configured live chat endpoint was smoke-tested during development; this does not verify every supported provider/model. Check the selected endpoint before the demo. |
| Xweather | Obtain the location/date forecast. [Forecast API documentation](https://www.xweather.com/docs/weather-api/endpoints/forecasts). | Wired into the application and tested with local HTTP fixtures. Live service access was not rechecked in this quality review; the Weather owner must record a successful demo request. |

SQLite and local embeddings provide local persistence/retrieval; they are not external
API calls. Credentials and personal databases are never part of the repository or CI artifacts.
