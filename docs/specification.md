# StudyDesk: product specification

## Purpose and scope

StudyDesk helps students keep study notes, track tasks, and ask questions
about their work in one desktop workspace. Weather provides supporting information
for daily planning. Calendar adds a month view and a saved agenda for important events.

This specification describes user-visible outcomes. Implementation choices belong
in [architecture.md](architecture.md). A feature marked **planned** is not a completed
MVP feature. This document does not promise accounts, reminders, cloud sync, or
cross-device access.

## Team and user stories

Team: **TUT0201, Group 05 — BA2210 Project Groups**. Members: Brian Zu, Heyuan Liu,
Yiyang Gao, Zang Kai, and Weichun Zhang. The roster was supplied by the project
owner on 2026-12-01, together with the name/account mappings below. Ownership
identifies who leads a story; it does not transfer credit for another person's code.

The 18 stories below describe implemented user goals, grouped by module and assigned lead. Each story maps to a use case below. Agent and Weather stories require their configured external services; US-W3 also uses the shared profile feature.

### US-A — Study assistance

**Lead:** Yiyang Gao (`ChuanBuJianRi`).

| ID | User story | Related use case |
| --- | --- | --- |
| US-A1 | As a student, I want to ask questions about my current note or a quoted passage, so that I can understand difficult study material in context. | UC-AQ |
| US-A2 | As a student, I want to request a summary or rewrite of my current note, so that I can review its main ideas or improve its explanation. | UC-AQ |
| US-A3 | As a student, I want to review and edit an assistant-generated note draft before confirming its creation, so that the saved note reflects what I want to keep. | UC-A |
| US-A4 | As a student, I want to review and edit an assistant-generated task title and deadline before confirming its creation, so that the task matches my intended work and schedule. | UC-A |

### US-T — Task management

**Lead:** Heyuan Liu (`yaakov-lio`).

| ID | User story | Related use case |
| --- | --- | --- |
| US-T1 | As a student, I want to create a task and edit its deadline, planned start/finish, and estimated duration, so that I can record what I need to do and plan time for it. | UC-T |
| US-T2 | As a student, I want to assign priorities and tags, search and filter tasks, and sort by deadline or priority, so that I can find relevant work and decide what to do next. | UC-T |
| US-T3 | As a student, I want to record when I start a task, mark it complete, and reopen it if more work is needed, so that my checklist reflects my actual progress. | UC-T |
| US-T4 | As a student, I want to confirm deletion of a task I no longer need, so that I can keep my checklist relevant while retaining the task if I cancel. | UC-T |

### US-N — Note management

**Lead:** Brian Zu (`Friedforks`).

| ID | User story | Related use case |
| --- | --- | --- |
| US-N1 | As a student, I want to create, edit, and explicitly save a note's title, content, and tags, so that I can reopen my study material after restarting the application. | UC-N |
| US-N2 | As a student, I want to preview Markdown formatting and LaTeX expressions in my notes, so that I can check that my explanations and equations are readable. | UC-N |
| US-N3 | As a student, I want to create nested folders and move notes between them, so that I can organize study material by course and topic. | UC-N |
| US-N4 | As a student, I want to search my notes, filter by tag, and sort the results, so that I can quickly find material when revising. | UC-N |

### US-W — Weather planning

**Lead:** Zang Kai (`zangkai233`).

| ID | User story | Related use case |
| --- | --- | --- |
| US-W1 | As a student, I want to request a forecast by city, optional province/state, and country, so that I can check the weather for the place where I plan to study or travel. | UC-W |
| US-W2 | As a student, I want to view the available daily forecasts for the coming week with dates, average temperatures, and conditions, so that I can compare days when planning outdoor activities. | UC-W |
| US-W3 | As a student, I want the weather view to reuse the location saved in my profile after reopening the application, so that I do not have to enter my usual location each time. | UC-W; shared profile integration |

### US-C — Calendar events

**Lead:** Weichun Zhang (`wzutoro`).

| ID | User story | Related use case |
| --- | --- | --- |
| US-C1 | As a student, I want to create an event with a title, date, and time and retrieve it after restarting the application, so that I can keep a lasting record of important appointments. | UC-C |
| US-C2 | As a student, I want to navigate between months, jump to today, and view either a selected day's events or all events in time order, so that I can inspect my schedule at different levels of detail. | UC-C |
| US-C3 | As a student, I want to select an event and confirm its deletion, so that I can remove a cancelled appointment without removing other events with the same title. | UC-C |

The Agent stories cover conversation and draft review. Notes and Todo own their
validation and persistence, including changes requested through assistant tools.
US-W3 coordinates weather with the shared profile implementation; it does not
assign sole authorship of that shared code to the Weather lead.

## MVP acceptance boundary

The runnable implementation covers UC-AQ, UC-A, UC-T, UC-N, UC-W, and UC-C. Technical
integration does **not** prove five completed individual contributions or course-team
approval. Each lead must review and demonstrate their flow, explain its design,
and provide actual contribution evidence before final submission.

| Included in the current baseline | Preview or future work |
| --- | --- |
| Saved note content/tags and nested folders; search, sorting and CRUD | Managed image storage; draft recovery |
| Saved task titles/dates, complete/reopen, search, sorting and CRUD | Reminders and notifications |
| Assistant answers and editable note/task creation drafts | Restored chat transcripts; assistant access to folder/profile metadata |
| Forecast queries and saved local profile location | Optional forecast cache |
| Calendar month navigation, event creation/listing/deletion, and durable local times | Event editing, recurrence, all-day events, reminders and time-zone conversion |
| Local API settings, local profile, preferences and guest state | User accounts and authenticated sign-in |

## Use cases

Each use case records actor, trigger, preconditions, success flow, alternatives,
and postconditions. These fields follow a conventional textual use-case structure;
check the exact lecture template before final submission if additional fields are required.

### UC-AQ: Discuss and revise study material

| Field | Description |
| --- | --- |
| Related user stories | US-A1, US-A2 |
| Assigned lead | Yiyang Gao (`ChuanBuJianRi`) |
| Scope / level | StudyDesk / user goal |
| Primary actor | Student |
| Supporting service | Configured chat-model API |
| Trigger | The student asks about the current note or selects a note-assistant action. |
| Preconditions | A saved note is selected; local-search assets and the model connection are configured; storage and network access are available. |

**Main success scenario**

1. The student opens the current note's assistant and enters a question, optionally quoting a passage, or selects **Summarize** or **Rewrite**.
2. The application sends the note context, request, and relevant saved memories to the model. The assistant can read the saved note through a Notes tool.
3. The application displays the streamed response. For a rewrite, a supported model can call the note-update tool, which validates and saves the change through the Notes use case.
4. The student reads the answer or inspects the updated note. When there are no unsaved editor changes, the editor reflects the saved update.

**Alternative and exception flows**

- Missing local assets, service failures, or tool failures are reported rather than presented as successful operations.
- If the editor has unsaved changes when an assistant update arrives, it retains the local text and indicates the conflict.
- The creation-review card applies to creating notes/tasks. An existing-note rewrite uses the update tool without that creation-review step.
- A saved tool update remains saved if a later response or memory-save operation fails.

**Postconditions:** A successful question or summary produces an answer; a successful rewrite tool call updates the saved note. Model output and tool availability depend on the configured service.

**Implementation:** [NotesAgentPanel](../src/main/java/view/NotesAgentPanel.java), [AgentInteractor](../src/main/java/use_case/agent/AgentInteractor.java), and [Notes use cases](../src/main/java/use_case/notes).

Acceptance demonstration: open a saved note, quote a passage, and ask for an
explanation. Request a summary, then a rewrite; inspect the saved note after the
update. Repeat with unsaved editor text and verify that it is retained when the
assistant update arrives. A live demonstration requires a working model service.

### UC-A: Review an assistant creation draft

- **Lead / story:** Yiyang Gao (`ChuanBuJianRi`) / US-A3, US-A4.
- **Actor:** Student.
- **Trigger:** The student asks the assistant to create a study note or task.
- **Preconditions:** The workspace is open, local-search assets are installed, the
  assistant connection is configured, and storage and network access are available.
- **Success guarantee:** Exactly the approved note/task content is created and the
  result is reported. The corresponding feature can display the created item.
- **Minimum guarantee:** Discarding a draft creates nothing; a failed creation is
  not presented as successful.

Main flow:

1. The student opens the assistant and describes the intended note or task.
2. The application retrieves saved memories and sends the request to the model.
   The prompt instructs the model to ask for essential missing information.
3. A draft appears with editable fields.
4. The student reviews and, if needed, edits the draft.
5. The student selects **Confirm & create**.
6. The application creates the item and reports the actual result.
7. The student opens Notes or My day and sees the created item.

Alternatives and exceptions:

- A deadline depends on an unknown exam/event date: the model is instructed to
  request that date before proposing a scheduled task. The student can inspect
  and correct the proposed deadline before confirmation.
- The student selects **Discard**, clears the conversation, or closes an
  unconfirmed draft: create nothing from that draft.
- Required text or the entered date is invalid: show a correction message and keep
  the draft editable.
- Missing assets or failed memory retrieval stop the request and display an error.
- A creation fails: display its failure on the draft card. An item already saved
  before a later model-response or memory-save failure remains saved; the whole
  conversation is not a single database transaction.
- A confirmed task deadline is saved with its title. Ambiguous/nonexistent local
  times at a daylight-saving transition are rejected by the Agent adapter. No reminder is scheduled.

Acceptance demonstration: ask for a task, change its name in the draft, confirm,
verify the changed name in My day, then propose and discard a second task and
verify no second task exists. Show date clarification separately if time permits.

### UC-T: Maintain a study checklist

- **Lead / story:** Heyuan Liu (`yaakov-lio`) / US-T1, US-T2, US-T3, US-T4.
- **Actor:** Student.
- **Trigger:** The student opens My day or adds a task.
- **Preconditions:** The workspace is open and local storage is accessible.
- **Success guarantee:** Accepted task changes remain available after reopening
  the workspace; completing a task affects only the selected task.
- **Minimum guarantee:** Invalid input does not create a task; failed operations
  are reported rather than silently presented as successful.

Main flow:

1. The student opens My day and sees previously saved tasks using the selected sort order.
2. The student enters a task name and optional deadline, then selects **Add**.
3. The new task appears as incomplete.
4. The student finds a task using search, status/date filters, or deadline/priority sorting.
5. The student edits its title, plan, deadline, priority, tags, or notes in Details; records its start; or marks it complete.
6. The task list reflects the accepted change.
7. The student closes and reopens the workspace and sees the saved names and states.

Alternatives and exceptions:

- The name is blank: show validation and create nothing.
- Several tasks have the same name: act on the selected task only.
- The student chooses **Delete**: ask for confirmation; cancellation preserves the
  task, confirmation removes it.
- Loading or saving fails: show an error and allow retry.
- Historical creation dates are unknown: display that they are unavailable rather
  than inventing dates. New creation, due and completion instants survive restart.
- A completed task can be reopened; reopening clears completion time, preserving its creation time and deadline.

Acceptance demonstration: create two tasks with different deadlines/priorities,
edit one task's plan, find it through search and sorting, record its start, then
complete and reopen it. Restart and verify the saved state. Cancel a deletion
once, then confirm it and verify the other task remains.

### UC-N: Save and retrieve a study note

- **Lead / story:** Brian Zu (`Friedforks`) / US-N1, US-N2, US-N3, US-N4.
- **Actor:** Student.
- **Trigger:** The student selects **New note**, opens an existing note, or searches.
- **Preconditions:** The workspace is open and local storage is accessible.
- **Success guarantee:** Explicitly saved note title, text, and tags can be retrieved
  after reopening the application.
- **Minimum guarantee:** A failed save does not discard the editor's text. Leaving
  an unsaved note offers a choice rather than silently discarding it.

Main flow:

1. The student creates a note and enters its title, content, and optional tags.
2. The student optionally previews the formatted content.
3. The student selects **Save** and receives the save result.
4. The student optionally creates nested folders or moves the note, then finds notes by browsing folders, searching, filtering by tag, or sorting results.
5. The student reads or edits the note and saves the changes.
6. After reopening the application, the saved content and tags are restored.

Alternatives and exceptions:

- Required title information is missing: explain the error and retain the draft.
- The student switches notes/folders, creates another note, or closes the workspace
  with unsaved edits: offer save, discard, or cancel. Switching the main sidebar
  page preserves the open editor in memory.
- The student deletes a note: confirm before removal.
- The assistant updates a note while the editor has unsaved work: preserve the
  local text and show the conflict/update state.
- Images link to local files: moving the original file can break the image.
  Importing image bytes into managed storage is future work.

Acceptance demonstration: save a tagged note with Markdown and a LaTeX expression,
inspect its preview, create a nested folder, and move the note into it. Find the
note through search and tag filtering, change the sort order, then restart and
verify its content and folder membership. Demonstrate the unsaved-edit guard.

### UC-W: Check a seven-day forecast

- **Lead / story:** Zang Kai (`zangkai233`) / US-W1, US-W2, US-W3.
- **Actor:** Student; supporting actor: weather service.
- **Trigger:** The student opens weather and requests a location forecast.
- **Preconditions:** Weather service access is configured; network access is available
  for a successful live request.
- **Success guarantee:** Display up to seven available daily forecasts, ordered by date,
  with conditions and average temperatures in Celsius.
- **Minimum guarantee:** Invalid input, unavailable forecasts, and service failures are
  explained; the UI does not invent weather values.

Main flow:

1. The student opens the weather control.
2. The student enters a city, optional province/state, and country, or uses the saved profile location.
3. The student chooses Show 7-day forecast.
4. The application displays up to seven available daily forecasts for that location.

Alternatives and exceptions:

- A city/country is missing or fields contain an incorrectly combined location: show validation feedback.
- No forecast is returned: explain that the forecast is unavailable. Fewer than seven
  returned days are displayed as available; historical weather is not supported.
- Credentials, connectivity, or the provider fail: report the error without
  presenting a fabricated result.
- The student changes the profile location: save it before changing the active
  header/weather. Restore the saved profile at startup. Clearing the profile keeps study data.

Acceptance demonstration: request a forecast for a manually entered location and inspect the dated daily results. Save a profile location, restart, and verify that Weather reuses it. Request an invalid/unavailable location and inspect the error. Explain that the header temperature is a daily average, not a live observation.

### UC-C: Maintain calendar events

- **Lead / story:** Weichun Zhang (`wzutoro`) / US-C1, US-C2, US-C3.
- **Actor:** Student.
- **Trigger:** The student opens Calendar in the sidebar.
- **Preconditions:** The workspace is open and local storage is accessible.
- **Success guarantee:** Created events can be listed after reopening;
  deleting a selected event leaves the other events unchanged.
- **Minimum guarantee:** Invalid input or failed storage is reported and
  does not silently lose the user's entry.

Main flow:

1. The student opens Calendar and views existing events.
2. The student enters a title, date (`YYYY-MM-DD`) and 24-hour time (`HH:mm`).
3. The student saves the event and sees it in the event list.
4. After reopening the application, the event is still available.
5. The student selects an event and chooses Delete selected, then confirms removal.

Alternatives and exceptions:

- A blank title, impossible date or invalid time is rejected; the form remains editable.
- Dates use years 0001–9999. Times remain local wall-clock values, with no automatic
  time-zone conversion, recurrence, reminder scheduling or all-day semantics.
- Month arrows and Today select a date; clicking a day filters its agenda and fills
  the creation date. All events restores the chronological list.
- Same titles/times are allowed; selection and deletion use unique event IDs.
- Cancelling deletion keeps the event. A failed delete/load preserves the displayed
  list and reports the failure. Refresh retries loading from storage.
- Failed creation keeps the draft. A pending operation prevents duplicate submission
  and closing. Closing with an unsaved title asks before discarding it.
- Switching pages keeps an event draft for the current session; drafts do not survive
  a crash or confirmed application close.

Acceptance demonstration: create two same-named events on different days, select a
day, use All events, restart and verify both, cancel one deletion, then confirm it
and verify the other event remains. Try February 30 and show the validation message.
The assigned owner still needs to review and demonstrate this integration; passing
tests is not evidence of individual authorship.

## Change control

When accepting a new feature, update its story and exceptions before describing it
as complete. Keep preview behavior separate from durable behavior. Record the lead,
related PR, test results, and demo steps in the pull request. Reconfirm the team scope
if a planned story is removed or reassigned; do not silently count it as delivered.

Technical traceability and test locations are in [architecture.md](architecture.md)
and [quality.md](quality.md). Remaining owner work is in [the final delivery checklist](../TODO.md).
