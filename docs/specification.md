# StudyDesk: product specification

## Purpose and scope

StudyDesk helps students keep study notes, track tasks, and ask questions
about their work in one desktop workspace. Weather provides supporting information
for daily planning. The intended calendar story adds a way to organize events.

This specification describes user-visible outcomes. Implementation choices belong
in [architecture.md](architecture.md). A feature marked **planned** is not a completed
MVP feature. This document does not promise accounts, reminders, cloud sync, or
cross-device access.

## Team and user stories

The project owner confirmed these five module assignments on 2026-11-28. GitHub
handles are used because full names have not been supplied. Ownership identifies
who leads a story; it does not transfer credit for another person's code.

| ID | User story | Lead | MVP use case | Current acceptance status |
| --- | --- | --- | --- | --- |
| US-A | As a student, I want to discuss my notes and review suggested changes before creating a note or task, so I can get assistance while staying in control of my work. | ChuanBuJianRi | UC-A: Review an assistant creation draft | Implemented; live model response time depends on the configured service. |
| US-T | As a student, I want to add, find, edit, finish, and remove tasks, so I can maintain an accurate study checklist and return to it later. | yaakov-lio | UC-T: Maintain a study checklist | Implemented for task names, durable dates, completion/reopening and sorting. |
| US-N | As a student, I want to write, organize with tags, find, and revise notes, so I can recover my study material later. | Friedforks | UC-N: Save and retrieve a study note | Implemented for saved content, tags, nested folders, membership and sorting. |
| US-W | As a student, I want to check a selected location's forecast for a chosen day, so I can plan activities around expected weather. | zangkai233 | UC-W: Check a daily forecast | Implemented; live demonstration requires a working weather service configuration. |
| US-C | As a student, I want to create, browse, and remove calendar events, so I can organize important dates. | wzutoro | UC-C: Maintain calendar events | **Partial: not available through the current desktop workspace.** The owner must complete and demonstrate the full flow. |

The assistant story owns the conversational interaction and review step. Todo owns
task validation and storage; Notes owns note validation and storage. Invoking these
features through the assistant is integration, not an extra independent story for
each team member. Weather supports planning without duplicating task management.

## MVP acceptance boundary

The accepted runnable baseline consists of UC-A, UC-T, UC-N, and UC-W. UC-C is a
team MVP target that is not yet accepted. Five assigned stories therefore do **not**
prove five completed member contributions. Each lead must demonstrate their own
complete flow and explain its design before final submission.

| Included in the current baseline | Preview or future work |
| --- | --- |
| Saved note content/tags and nested folders; search, sorting and CRUD | Managed image storage; draft recovery |
| Saved task titles/dates, complete/reopen, search, sorting and CRUD | Reminders and notifications |
| Assistant answers and editable note/task creation drafts | Restored chat transcripts; assistant access to folder/profile metadata |
| Forecast queries and saved local profile location | Optional forecast cache |
| Local API settings, local profile, preferences and guest state | User accounts and authenticated sign-in |

## Use cases

Each use case records actor, trigger, preconditions, success flow, alternatives,
and postconditions. These fields follow a conventional textual use-case structure;
check the exact lecture template before final submission if additional fields are required.

### UC-A: Review an assistant creation draft

- **Lead / story:** ChuanBuJianRi / US-A.
- **Actor:** Student.
- **Trigger:** The student asks the assistant to create a study note or task.
- **Preconditions:** The workspace is open and the assistant connection is configured.
- **Success guarantee:** Exactly the approved note/task content is created and the
  result is reported. The corresponding feature can display the created item.
- **Minimum guarantee:** Discarding a draft creates nothing; a failed creation is
  not presented as successful.

Main flow:

1. The student opens the assistant and describes the intended note or task.
2. The assistant asks for missing information when necessary.
3. A draft appears with editable fields.
4. The student reviews and, if needed, edits the draft.
5. The student selects **Confirm & create**.
6. The application creates the item and reports the actual result.
7. The student opens Notes or My day and sees the created item.

Alternatives and exceptions:

- A deadline depends on an unknown exam/event date: request the date before
  proposing a scheduled task. Do not invent it.
- The student selects **Discard**, clears the conversation, or closes an
  unconfirmed draft: create nothing from that draft.
- Required text or the entered date is invalid: show a correction message and keep
  the draft editable.
- The model or save operation fails: show an error; do not claim the item was saved.
- A confirmed task deadline is saved with its title. Ambiguous/nonexistent local
  times at a daylight-saving transition are rejected by the Agent adapter. No reminder is scheduled.

Acceptance demonstration: ask for a task, change its name in the draft, confirm,
verify the changed name in My day, then propose and discard a second task and
verify no second task exists. Show date clarification separately if time permits.

### UC-T: Maintain a study checklist

- **Lead / story:** yaakov-lio / US-T.
- **Actor:** Student.
- **Trigger:** The student opens My day or adds a task.
- **Preconditions:** The workspace is open and local storage is accessible.
- **Success guarantee:** Accepted task changes remain available after reopening
  the workspace; completing a task affects only the selected task.
- **Minimum guarantee:** Invalid input does not create a task; failed operations
  are reported rather than silently presented as successful.

Main flow:

1. The student opens My day and sees previously saved tasks, newest first.
2. The student enters a task name and selects **Add**.
3. The new task appears as incomplete.
4. The student finds a task using search or status filters.
5. The student edits its name or marks it complete.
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

Acceptance demonstration: create two tasks, rename one, complete the other, reopen
the app, verify both states, then delete a selected task with confirmation.

### UC-N: Save and retrieve a study note

- **Lead / story:** Friedforks / US-N.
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
4. The student finds the note using search or a tag filter.
5. The student reads or edits the note and saves the changes.
6. After reopening the application, the saved content and tags are restored.

Alternatives and exceptions:

- Required title information is missing: explain the error and retain the draft.
- The student switches notes or leaves with unsaved edits: offer save, discard, or cancel.
- The student deletes a note: confirm before removal.
- The assistant updates a note while the editor has unsaved work: preserve the
  local text and show the conflict/update state.
- Images link to local files: moving the original file can break the image.
  Importing image bytes into managed storage is future work.

Acceptance demonstration: save a tagged note, search for it, edit and save it,
reopen the application, and verify its content. Demonstrate the unsaved-edit guard.

### UC-W: Check a daily forecast

- **Lead / story:** zangkai233 / US-W.
- **Actor:** Student; supporting actor: weather service.
- **Trigger:** The student opens weather and requests a location/date forecast.
- **Preconditions:** Weather service access is configured; network access is available
  for a successful live request.
- **Success guarantee:** Display the requested day's forecast condition and average
  temperature in Celsius when available.
- **Minimum guarantee:** Invalid input, unavailable dates, and service failures are
  explained; the UI does not invent weather values.

Main flow:

1. The student opens the weather control.
2. The student enters or uses the selected location and a forecast date.
3. The student requests the forecast.
4. The application displays the available daily forecast for that location/date.

Alternatives and exceptions:

- The date or location is invalid: show validation feedback.
- The requested day is outside the provider's available forecast: explain that the
  forecast is unavailable; historical weather is not supported.
- Credentials, connectivity, or the provider fail: report the error without
  presenting a fabricated result.
- The student changes the profile location: save it before changing the active
  header/weather. Restore the saved profile at startup. Clearing the profile keeps study data.

Acceptance demonstration: request one valid forecast and one invalid/unavailable
date. Explain that the header temperature is a daily average, not a live observation.

### UC-C: Maintain calendar events (planned end-to-end flow)

- **Lead / story:** wzutoro / US-C.
- **Actor:** Student.
- **Trigger:** The student opens the planned calendar feature.
- **Target preconditions:** Calendar UI and durable event storage are integrated.
- **Target success guarantee:** Created events can be listed after reopening;
  deleting a selected event leaves the other events unchanged.
- **Target minimum guarantee:** Invalid input or failed storage is reported and
  does not silently lose the user's entry.

Intended main flow:

1. The student opens Calendar and views existing events.
2. The student enters an event title and its time.
3. The student saves the event and sees it in the event list.
4. After reopening the application, the event is still available.
5. The student selects an event and removes it using the agreed deletion flow.

Owner decisions still required: event date/time format, time zone behavior,
validation, deletion confirmation, and error recovery. Current use-case tests are
partial implementation evidence, not evidence of a completed desktop story.
The owner must connect the UI and durable storage and perform this demonstration.

## Change control

When accepting a new feature, update its story and exceptions before describing it
as complete. Keep preview behavior separate from durable behavior. Record the lead,
related PR, test results, and demo steps in the pull request. Reconfirm the team scope
if a planned story is removed or reassigned; do not silently count it as delivered.

Technical traceability and test locations are in [architecture.md](architecture.md)
and [quality.md](quality.md). Remaining owner work is in [optimization.md](optimization.md).
