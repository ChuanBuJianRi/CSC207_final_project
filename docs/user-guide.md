# StudyDesk user guide

[Project overview and specification](../README.md)

## Workspace behavior

The workspace now saves local profiles, locations, task dates, folder hierarchies,
note membership, sort preferences, task filters, and the last selected page in SQLite.
Choose **Continue as guest** to defer profile setup without a prompt on every restart;
use the user menu to create/edit a profile later. This is a single local workspace,
not an authenticated account system. Clearing the profile keeps notes and tasks.

Task sorting keeps unfinished tasks first, with newest, oldest, title A–Z, priority, or due
soonest ordering within each group. Completing or reopening a task reorders it immediately. Notes offer recently
edited, newest created, and title A–Z. Unknown legacy task dates remain unavailable.
Images are Markdown links to their original local files; chat history and unsaved
drafts are not restored after restart. Calendar reminders, recurring events and
cloud sync remain outside this iteration. See [final delivery checklist](../TODO.md).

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
  exam date. Choose **End of day** for a date-only deadline (stored as 23:59 local time).
- **Todo** — add, edit, complete, reopen, and delete tasks saved locally in SQLite.
  Search by title or tag and use the status and date filters. Choose a saved sort order.
  Open **Details** to set the planned start and finish, estimate, deadline,
  priority, tags, or notes. Choose **Start** to record when work begins.
  The task list shows a countdown to its deadline or planned finish, and the
  details page shows the recorded start and completion times. Deletion asks for confirmation.
- **Notes** — Markdown notes with tags, search, and a split source/live
  preview.
- **Weather** — up to seven Xweather daily forecasts for a location.
- **Calendar** — month navigation and a saved agenda, showing the same to dos as My day.

### Date and duration controls

Task deadlines, planned start/finish, assistant task drafts, and calendar to dos
use the same date picker. Click the date button, then scroll each column or use
its previous/next buttons and arrow keys. Hours run from **00:00** to **23:00**;
there is no minute or free-text input. Changing the month or year adjusts the day
for short months and leap years. **Apply** saves the selection; **Cancel** keeps
the previous value. Optional task dates can be cleared. Planned dates support
**Date only**, and deadlines support **End of day**.

Estimated duration uses day and hour wheels. Task countdowns show days/hours or
**<1h**. Existing saved minute-level times and estimates are preserved when left
unchanged, including when saving unrelated fields.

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
- Free-form chat scoped to the open note, with a branded model picker and
  multiline input. Medium reasoning is automatic. Replies stream in as Markdown.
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

### Assistant images and defaults

Both assistant windows support **Add images**, clipboard image paste (⌘/Ctrl+V),
and image files dropped into the composer. PNG and JPEG files are accepted, up to
four per message. Each source file must be at most 10 MB and 32 million pixels;
images are resized to at most 2048 pixels on the longest edge (further reduced
when needed), and the prepared attachments must total at most 4 MB. The preview
shows what is attached; use **×** to remove an image. An image-only message is
also valid. **Enter** inserts a line; **⌘/Ctrl+Enter** sends the message. Failed
requests restore the text and attachments for retry.

Image payloads are sent to the configured model endpoint with your message.
GPT, Gemini and Claude protocol adapters encode image inputs; the chosen model
and endpoint must support vision. DeepSeek chat remains text-only, with a prompt
to switch models before sending images. Recent images remain in the in-memory
conversation for follow-up questions, bounded to four turns and 4 MB of image
context. New conversation clears that context. Image bytes are not stored in the
SQLite semantic memory store.

Reasoning is fixed to **Medium**, with no effort control in either window.
Known GPT-5/GPT-6 model IDs request `service_tier: priority`; supported Claude
Opus 5.5, Fable 5.2 and Mythos 5.2 IDs request `speed: fast`. Gemini and DeepSeek
receive no invented Fast parameter. If an endpoint explicitly rejects the Fast
setting with HTTP 400, 403 or 422, the client retries once without that setting.
Authentication failures, other errors and partially streamed replies are not
retried. Fast availability and pricing depend on the configured service; its
actual processing speed is not guaranteed by the UI.

Protocol references: [OpenAI images](https://developers.openai.com/api/docs/guides/images-vision?api-mode=chat),
[OpenAI Fast](https://developers.openai.com/api/docs/guides/fast-mode),
[Gemini content](https://ai.google.dev/api/generate-content),
[Claude vision](https://platform.claude.com/docs/en/build-with-claude/vision), and
[Claude Fast](https://platform.claude.com/docs/en/build-with-claude/fast-mode).
Local fixture tests cover the serialized requests and fallback behavior; these
changes have not been verified against a live account.

### Calendar

Calendar and My day show the **same to dos**. Choose **Add to do** to create a
shared task. Select **Date and hour · 24h**, scroll year/month/day/hour, then
choose **Apply**. Hours run from 00:00 to 23:00. Applying an existing value such
as 14:37 now produces 14:00 even if no wheel was moved.

Dated tasks appear on their deadline date. If there is no deadline, Calendar
uses the planned start, then the planned finish. Date-only deadlines display as
**Date only**. The month cells display task titles and counts; hover for full
details, and click a day to filter the agenda. **All to dos** also lists tasks
with **No date**. Completed tasks remain visible with a check mark.

Use **Complete** or **Reopen** to change the same task in My day. **Delete
selected** removes it from both views after confirmation. Edit its title,
deadline or planning details in My day; Calendar refreshes automatically.
Refresh requests received during a pending operation are replayed afterward.

Old calendar Events are imported once into the shared task table when the
updated application starts. Their times are rounded down to the same whole
hour. Original calendar rows remain archived, existing tasks are preserved,
and deleted imported tasks do not reappear on later startups. Recurrence and
reminders are not implemented.

### Weather

The lower-left sidebar displays an animated GIF for today's forecast at the saved
profile location: sun, clouds, rain, snow, or a thunderstorm. Click it to open the
forecast panel. The date is checked in the forecast location's time zone, and the
profile forecast refreshes every 30 minutes while the workspace is open. Missing
locations, loading, failures, and missing forecasts for today use a neutral image.
A manual lookup for another city does not replace the saved location's sidebar
forecast. These are daily forecasts, not live weather observations.

Open the weather control in the workspace header or click the sidebar animation. Enter **City**, optional
**Province / State**, and **Country** in separate fields, then choose
**Show 7-day forecast**. The result lists up to seven available daily forecasts
with dates, average temperatures in Celsius, and conditions. Historical weather
is not implemented. The saved profile location can also supply the weather location.

In the project root, set the combined Xweather credential in the local `.env` file:

```dotenv
xweatherapi=<client_id>_<client_secret>
```

If both `XWEATHER_CLIENT_ID` and `XWEATHER_CLIENT_SECRET` are set in the process
environment, that pair takes precedence. Start the app with the project root as
the working directory. Do not commit credentials.

`GetWeatherInputBoundary` provides the weather use-case boundary. Registering
Weather as an assistant tool remains future work.

### Local data

Todo tasks (shared by My day and Calendar), notes, and agent chat memories share one embedded SQLite database:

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

The model dropdown is editable. Model IDs starting with `gemini-` use the Gemini
protocol; `claude-` uses Claude. Other IDs use the OpenAI-compatible protocol,
including `deepseek-` with provider-specific options. The selected model must be
available through the configured endpoint and support the requested capabilities.
Changing the model name alone does not configure a different provider account.

### How to run

1. Install JDK 11+ and Maven 3.9+ (or use the Maven bundled with your IDE).
2. Configure the model API key and base URL as above.
3. Download local search assets once: `java database/SetupLocalSearch.java` (JDK 11+, about 135 MB for model/tokenizer).
4. Run quality checks and tests: `mvn -Djava.awt.headless=true clean verify`. Include real local search after asset setup with `mvn -Djava.awt.headless=true -DlocalSearchTests=true verify`.
5. Launch the app: `mvn -q compile exec:java`, or run `app.Main` from your IDE.

The `data/notes.db` file is created automatically; no manual schema setup is
required.

### Shared data access and bilingual retrieval

Both Agent panels share the same local semantic memory store and SQLite file as
Notes. `LOCAL_SEARCH_DIR` selects the model/extension directory (default
`database/local-search`). Embeddings are generated locally in Java and support
Chinese/English cross-language queries. Notes CRUD, Todo, and Calendar do not
require model assets or a network connection. Every assistant request retrieves
memory first, so both assistant panels require the local assets as well as the
configured remote model API. Saved note bodies are accessed through Notes tools;
saving a note does not automatically add its body to the memory vector index.

See [shared data-access interfaces](data-access.md) for implemented module
contracts and proposed integration conventions. See [database setup](../database/README.md)
for model installation, supported platforms, vector rebuilds, and configuration.
Downloaded assets and database files are gitignored; they are not included in the repository.
