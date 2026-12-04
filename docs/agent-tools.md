# Agent tools

Both agent panels share native tool access to Notes and Todo. Tools are registered in
`AgentToolDispatcher` and invoked by `AgentInteractor`; the model chooses a
tool, the dispatcher calls the relevant use case **input boundary**, and the
confirmed result is sent back to the model.

## Todo tools

| Tool | Parameters | Result |
| --- | --- | --- |
| `add_task` | `title` (required nonblank string); Agent draft metadata: `dueAt` (optional local `yyyy-MM-dd` or `yyyy-MM-ddTHH:mm`), `timingNote` (optional explanation) | New task ID, title, completion state, and saved deadline/timestamps |
| `list_tasks` | No parameters | `{tasks: [...]}` with task IDs, titles, completion states, and saved timestamps, in creation order |
| `complete_task` | `taskId` (required nonblank string) | Updated task `id`, `title` and `completed` |
| `edit_task` | `taskId` and `title` (required nonblank strings) | Updated task `id`, `title` and `completed` |
| `delete_task` | `taskId` (required nonblank string) | `{id, deleted: true}` after the user confirms in the app |

These tools call the Todo use cases through `TodoAgentTools` and share the
Todo tab's SQLite store. Successful writes schedule a Todo refresh on Swing's
event thread. If multiple tasks match a title, ask the user to choose the task
before completing, editing, or deleting it. Cancelling the confirmation leaves
the task in place.
Missing arguments, unknown IDs and storage failures return a tool error.

Both chat windows show an editable task name and deadline before confirmation.
`ReviewedToolPolicy` coordinates creation review, and `TodoAgentTools` passes the
approved title and deadline to the add-task use case. The SQLite store persists
them together; `list_tasks` includes saved dates. No notification is scheduled.

Keep names concise (for example, `CSC 236 review`) and put scheduling phrases in the
deadline metadata. Ask for an unknown exam/event date before calculating a relative
deadline. Date-only deadlines use 23:59 local time, explained in the draft. Current
conversation context and the machine's current date/time are supplied to resolve follow-up
answers. See [the user guide](user-guide.md).

## Notes tools

| Tool | Parameters | Result |
| --- | --- | --- |
| `list_notes` | `query` (optional string), `tag` (optional string), `limit` (optional integer 1-50, default 20) | `{notes, count, more?}`; each note has `id`, `title`, `tags`, `updatedAt` |
| `read_note` | `id` (required string) | note metadata plus `markdown` (truncated after 20,000 characters) |
| `create_note` | `title` (required string), `markdown` (optional string), `tags` (optional string array) | new note `id`, `title`, `tags`, `updatedAt` |
| `update_note` | `id` (required string), plus at least one of `title`, `markdown`, `tags` | updated note `id`, `title`, `tags`, `updatedAt` |
| `delete_note` | `id` (required string) | `{deleted:true, id}` |

`update_note` replaces only the fields it receives. `delete_note` is permanent
and should only be used when the user explicitly asks to delete a note; the
tool description says so.

### Tool schemas

The tools use simple JSON Schema (`type`, `properties`, `required`,
`description`). The source schemas are provider-neutral:

```json
{
  "type": "object",
  "properties": {
    "query": {"type": "string", "description": "Text to match in titles or markdown."},
    "tag": {"type": "string", "description": "Only return notes with this tag."},
    "limit": {"type": "integer", "description": "Maximum notes to return (1-50, default 20)."}
  }
}
```

`read_note`, `delete_note`, `create_note` and `update_note` use the same shape
with their respective fields. Gemini receives an OpenAPI-style conversion of
the schema (uppercase type names and only supported keywords).

## Java layers

```text
AgentToolDispatcher
  -> ListNotesInputBoundary / GetNoteInputBoundary /
     CreateNoteInputBoundary / UpdateNoteInputBoundary / DeleteNoteInputBoundary
  -> NotesToolCaptures.*
       -> shared NotesPresenter (write tools only) -> NotesViewModel -> NotesPanel
  -> AgentToolResult -> AgentInteractor -> model
```

- Read/list tools only capture their output; they do **not** replace the
  user's visible note list.
- Create/update/delete tools delegate to the shared `NotesPresenter` so the
  Notes tab refreshes. `NotesPanel` reloads with its current search/tag filter.
- Tool failures are returned to the model as error content, so it can explain
  or retry; they do not crash the chat.
- The agent loop is bounded to 5 tool rounds; each assistant tool-call turn is
  followed by one grouped tool-result message.

## Provider support

| Provider | Request shape | Tool result shape |
| --- | --- | --- |
| OpenAI / DeepSeek | `tools:[{type:"function",function:{name,description,parameters}}]`, `choices[].message.tool_calls` | `role:"tool"` messages with `tool_call_id` |
| Gemini | `tools:[{functionDeclarations:[...]}]`, `candidates[].content.parts[].functionCall` | `functionResponse` parts in one user content |
| Claude | `tools:[{name,description,input_schema}]`, content blocks with `type:"tool_use"` | `tool_result` blocks in one user message |

DeepSeek uses the OpenAI-compatible path; `reasoning_effort` is omitted for
`deepseek-*` models. Use `deepseek-chat` for tool calling; `deepseek-reasoner`
may reject tools.

## Failure cases

- Missing or invalid JSON arguments.
- Missing required fields (`title`, `id`).
- Unknown note id.
- Blank title.
- Storage/database failure.
- Deleting an already-deleted note.
- Provider tool-support or API errors.

Tool errors are passed back to the model as `AgentToolResult.failure(...)`
content; the UI receives the same error through `NotesPresenter` for write
tools.

## Configuration

No tool-specific configuration is required. Model credentials and the local
database path are documented in `README.md` and `database/README.md`.

## get_weather (planned agent integration)

Queries the daily forecast for one location and date.

### Required inputs

| Parameter | Type | Format |
| --- | --- | --- |
| city | String | Xweather location, for example `toronto,on,ca` |
| date | String | ISO date: `YYYY-MM-DD` |

Both parameters must be nonblank.

### Java entry point

Interface: `use_case.weather.GetWeatherInputBoundary`

Input: `use_case.weather.GetWeatherInputData`

```java
weatherInputBoundary.execute(
        new GetWeatherInputData(city, date));
```

The dispatcher must invoke the weather use case rather than call
the HTTP client directly.

### Outcome

Results are reported through `GetWeatherOutputBoundary`.

- Success: `prepareSuccessView(GetWeatherOutputData outputData)`
- Failure: `prepareFailView(String errorMessage)`

Success fields:

- city
- date
- temperature: average temperature for the daily forecast period,
  in degrees Celsius
- condition: weather description

The agent integration must capture the reported outcome before
claiming success. Returning from `execute()` alone does not mean
the query succeeded.

### Failure cases

- Blank city or date
- Invalid date format or nonexistent date
- Location rejected by the provider
- Requested date absent from the returned forecast
- Missing credentials or denied API access
- Request limit reached
- Network failure
- Incomplete or invalid response

### View updates

The weather presenter updates `WeatherViewModel`.
`WeatherPanel` listens for changes and refreshes on the Swing EDT.
Agent integration should preserve this refresh behaviour.

### Confirmation

No confirmation is required for this read-only query.

## Assembly and review policies

`app.TodoAgentToolFactory` assembles Todo tools with factories for individual input/output
boundaries. `TodoAgentTools` translates arguments/results and performs no Interactor
construction. Each call receives a fresh result capture. Existing note tools likewise
receive their use cases through input boundaries.

`AgentToolPolicy` supplies reviewed creation definitions and selects which tools require
confirmation. `ReviewedToolSession` owns per-turn confirmation, identity checks,
discard handling and duplicate suppression. `StudyAgentPrompt` supplies study guidance;
`AgentInteractor` contains no tool-name-specific branches. See `docs/agent-interfaces.md`
for extension examples and the current note/task review form limitation.
