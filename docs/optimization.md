# Desktop workspace optimization and backend handoff

Related delivery documents: [product specification and confirmed owners](specification.md),
[architecture and design rationale](architecture.md), and [quality evidence](quality.md).

## Scope and ownership

This iteration redesigns the Swing frontend around a desktop note-taking and task assistant. It does **not** implement other teammates' backend stories. The Agent use case and controller now support editable creation review. Other feature use cases/adapters, entities, data access, database schemas, and `AppBuilder` wiring are unchanged by this iteration. Earlier merged backend changes remain intact.

All UI copy and this handoff are in English. Keep Java 11 and Swing. The new dependency is `com.formdev:flatlaf:3.7`, an Apache-2.0 Swing look-and-feel library. `WorkspaceTheme.install()` runs before component construction. Icons are local, scalable Java2D drawings in `WorkspaceIcon`; no icon service or embedding API is involved.

References: [FlatLaf documentation](https://www.formdev.com/flatlaf/) and [shared data-access contracts](data-access.md).

## What a user can do now

| Area | Entry and workflow | What is actually saved |
| --- | --- | --- |
| Tasks | **My day** → type a title → **Add**. Newest tasks appear first. The title has a creation-date subtitle in `yyyy-MM-dd` format when known. Search by title; filter All/Pending/Done. Select a row → **Edit**, **Delete**, or **Complete**. Click its left checkbox or press Space to complete it. | Existing task create/read/rename/delete/complete use cases and SQLite persistence are reused. Creation dates are known for tasks added through My day or confirmed Agent drafts during this session; see the Todo handoff below. |
| Task dates | **Set due date** beside the create form applies to the next successfully created task. Click a row's right side or select it → **Edit due date**. Choose Apply or Clear. | Session-only. No database date fields are added. |
| Notes | **Notes** → **New note** → enter title/body/tags → **Save**. Search and tag filters use the existing use case. Select to read/edit; Save updates; **More → Delete note…** confirms. | Existing note CRUD and SQLite storage are reused. |
| Folders | Folder **+** creates inside the current folder; click a folder (or select it and press Enter) to enter it; **Back** returns to its parent; **… → Rename folder…** edits; **… → Delete folder…** moves its note references to Unfiled. Drag a saved note onto a folder, or use **More → Move to folder…**. New notes saved while viewing a folder join it. | Session-only nested organization with stable folder IDs. Note text/tags are not rewritten to simulate a folder. Deleting a folder does not delete notes. |
| Images | **Images → Insert image…** opens a chooser; dropping image files into the Markdown editor inserts them. **Images → Manage images…** replaces/removes inserted images or edits their descriptions. Preview shows the image; Save persists the Markdown. | Local file links inside normal note Markdown. Files are not copied, uploaded or deleted. Moving/deleting the original image breaks the link. |
| User | First launch offers a display name and cascading Country → Province / State → City selectors. It can be deferred. Top-right user icon → **Edit profile & location**, **Reset session profile**, or **AI connection settings**. | Profile/location are session-only. Existing AI settings retain their existing persistence. This is not a login or authenticated account. |
| Weather | Top-right weather button shows the first returned forecast day's temperature and a condition icon. Click for the existing forecast view. Applying a profile location uses the existing weather controller. | Uses existing provider configuration. Errors show “Weather unavailable”; no fabricated temperatures. The value is a daily-average forecast, not a live observation. |
| Assistant | Bottom-right robot opens the general assistant from My day, or the current-note assistant from Notes. Quote-to-agent also opens the note assistant. | Existing chat, note-tool, task-tool and memory behavior. Clearing visible conversation does not delete persisted memories. |

The completion checkbox currently supports **mark complete only**. Undo completion requires a backend operation that does not yet exist. Previously completed tasks have no known completion timestamp, so the UI does not invent a timing emoji for them.

Session-only values are marked in the relevant profile, folder and due-date controls. They reset after restart. Do not present them as production persistence or real account creation.

## Persistence responsibilities and delivery checklist

Existing task CRUD and saved note title/body/tags already use SQLite. The missing
persistence is mainly in the newer workspace features listed below. A visible UI
change or a successful API request is not sufficient evidence that data survives
restart. Owners are listed by module; the team should assign actual people.

My day now explicitly loads stored tasks when its view is constructed, as well as
when returning to the page. The initial `CardLayout` page does not reliably receive
`componentShown`; relying only on that event left saved tasks invisible at startup.
A regression test creates and completes tasks through the UI against temporary
SQLite storage, then constructs a fresh DAO/controller/view and verifies the initial
page restores titles, completion states and newest-first order without switching pages.
This frontend loading fix does not add persistence for task dates or user profiles.

| Responsible module | Current state | Required saving and loading work | Completion evidence |
| --- | --- | --- | --- |
| Todo | Titles and completed flags persist; creation dates, due dates and completion timestamps are absent from the backend. | Save `createdAt`, nullable `dueAt` and nullable `completedAt`; create the task and its selected deadline together; support changing/clearing a deadline and reopening completion; return all fields on create/list/edit/complete. Preserve original creation time and newest-first presentation. | Create manually and through Agent, set/change/clear deadlines, complete/reopen, restart, and verify dates, state, order and completion faces. Old unknown dates remain unknown. |
| Notes | Explicit **Save** already persists title, Markdown and tags. Unsaved editor drafts are not durable. | Preserve current note CRUD. Return success only after commit; retain dirty editor content on failure. Define draft recovery/autosave separately if required, including when drafts are restored or discarded. Do not describe current manual Save as autosave. | Save/reopen/restart retains exact content and tags. Simulated save failure keeps the edited text and shows an error. Leaving an unsaved note still offers save/discard/cancel. |
| Notes / folders | Folder names and note membership exist only in memory. | Persist folder create/rename/delete and note-to-folder relationships by stable IDs. Drag/drop and menu moves call the same use case. Creating a note inside a folder must save both the note and its membership, or report a partial failure explicitly. Folder deletion preserves notes in Unfiled. | Restart restores folders and memberships; rename preserves membership; move failure leaves the original location; folder deletion does not delete notes. |
| Notes / attachments | Note Save persists Markdown image links, but image bytes remain in the original external file. | Import/copy images into app-managed storage; persist attachment metadata and note references; support replace/remove/description changes and draft cleanup. Coordinate image and note saves so failures do not produce broken references or orphan files. | Saved images still render after restart and after the original source file moves. Failed imports/saves preserve existing note content and images. |
| User / profile | Name, country, region, city and profile state reset on restart. AI connection settings already use their existing local settings store. | Implement profile CRUD and save stable location IDs/codes plus display names and time zone. Load the active profile at startup, show onboarding only when needed, and publish changes to Weather. Clarify whether reset clears a saved profile or only a form. Keep profile persistence separate from AI connection settings. | Profile/location survive restart; changed location is restored; cleared/deleted profile does not silently remove notes or tasks. |
| Weather | The header refreshes from a supplied profile and ignores superseded results. | The Profile owner must load the active profile at startup and pass it to the shell. Forecasts are fetched on demand. | Weather tests cover a fresh panel receiving a profile, rapid changes, clearing and manual lookup. A full restart with saved data awaits the Profile backend. |
| Agent | Confirmed task/note drafts use existing creation tools and persistence; review cards and visible chat history are temporary. Memories persist separately. | Keep confirmation before creation and use the feature owner's save result. Integrate new date/folder/attachment fields only after their use cases exist. If resumable chat is required, add conversation/message storage and restoration; semantic memory alone is not chat history. Define separate clear-history and delete-memory actions. | Discard creates nothing; confirmation saves edited fields once; failure never reports success. Saved objects appear in their feature after restart. Chat restoration is tested separately if implemented. |
| Shared data access / integration | Shared SQLite storage exists; new workspace fields/tables are not yet migrated. | Coordinate versioned, repeatable migrations and shared DTO contracts with each feature owner. Preserve existing IDs and records, use transactions for related writes, and document schema/contracts in `data-access.md`. Keep DAO access out of Swing views. | Upgrade a populated old database, rerun migration, restart, and confirm no data loss or duplicates. Exercise failed writes and transaction rollback against a temporary database. |

Every owner must deliver the write use case, startup/read path, presenter/view-model
updates, error handling, migration where needed, and restart tests together. Frontend
integration should show a pending save state, then success only after durable storage
confirms it. A failed save keeps the draft and allows correction/retry; it must not
clear the editor or display a success toast. Prevent duplicate submissions while a
write is pending. Related records need an atomic save or a documented recovery path.

Suggested delivery order: Todo dates and profile persistence; folders and managed
attachments; then optional note draft recovery, chat restoration and weather caching.
Feature owners implement their own use cases and storage. Frontend integration replaces
the in-memory prototypes only after those contracts are available; the current UI work
does not implement these backend items on their behalf.

## Frontend layout and integration points

The workspace uses blue accents, a light blue-gray canvas and white editing surfaces.
The compact header combines a blue calendar tile, workspace/profile greeting, full
English date and a local-time badge. Its clock refreshes while the view is displayed.
Decorative slogans have been removed. Notes groups search, tag filters, folders and
the note list in the left library column. The right side contains title, tags, a
compact action bar and the editor. Preview starts hidden and can be toggled on;
an external note change automatically reveals its diff. Image operations are in
**Images**; move, quote and delete operations are in **More**. Folder rename/delete
are in the folder header's **…** menu. All existing CRUD controls remain available.

My day uses soft blue, lavender and sky-blue task cards. Each task keeps its assigned
color during the session when edited or filtered. These colors are decorative,
not priority or deadline categories. Completed cards fade and their titles are struck
through; selected cards have a blue outline. Completion at any time before or exactly
at the deadline receives a happy face.
The list has a persistent **Task name** / **Due date** header. Header and rows share
the same name inset and due-column width so labels stay aligned while resizing or scrolling.

- `view/MainFrame.java`: two navigation pages; user/settings menu; weather header; on-demand assistant windows.
- `view/WorkspaceTheme.java`, `view/WorkspaceIcon.java`: shared visual tokens and icons.
- `view/TodoPanel.java`: existing controller integration, row checkbox, due-date controls and completion presentation.
- `view/NotesPanel.java`: existing note editing, search, previews, dirty-draft protection, folder filtering, local image actions, assistant opening.
- `view/NoteFolders.java`: folder controls and note drag/drop.
- `view/NoteImages.java`: image validation and Markdown references. Images are limited to 20 MB and 32 million pixels; unreadable images are rejected. Normal text paste/copy remains available.
- `view/WorkspaceSession.java`: deliberately in-memory folder/date presentation prototype. **Do not turn this class into a JDBC DAO.** Replace it with owner-defined controller/view-model integration as backend stories land.
- `view/ProfileDialog.java`: temporary profile form; replace its in-memory profile with a user use case.
- `view/LocationPicker.java`, `view/LocationCatalog.java`: read-only cascading location choices. The compressed offline catalog loads on a background worker and is cached; no location API key is needed. Built-in keyboard prefix selection is available. **Clear location** resets all three selectors. Editing restores a saved valid combination; missing saved entries require reselection. Countries/regions without catalog entries show an unavailable state rather than invented options.
- `src/main/resources/view/locations/`: country/subdivision/city display data derived from Countries States Cities Database, snapshot `v5.2.0-export.1`, under ODbL 1.0. See bundled `NOTICE.md` and `LICENSE-ODbL.txt` for source, transformations and attribution. The compact derivative is distributed in full as gzip JSON; it is independent of user-data persistence. The community catalog is not exhaustive.
- `view/WeatherPanel.java`: `compactButton()` and `useProfileLocation(city, province, country)` adapt the existing view for the shell.

Controllers/use cases continue to own validation and persistence. The frontend must not call another module's DAO directly. Keep network/file-intensive work off the Swing event dispatch thread; publish presenter/view-model changes back to it. Preserve unsaved note drafts on external updates and prompt before discarding them.

## Backend work requested from each feature owner

The following are **proposed contracts, not implemented Java interfaces**. Owners should agree on names and DTOs before coding and update `data-access.md` when implemented. Do not assume the UI prototypes provide authorization, persistence, authentication, or multi-user isolation.

### User/profile owner

Provide create/read/update/delete profile use cases. Suggested profile DTO:

```text
UserProfile: id, displayName, city, region, countryCode, timeZone, createdAt, updatedAt
CreateProfile(displayName, location, timeZone) -> UserProfile
GetActiveProfile() -> optional UserProfile
UpdateProfile(id, changes) -> UserProfile
DeleteProfile(id, dataDisposition) -> outcome
```

Separate a local profile from authentication. If sign-in is required, agree on a real identity provider and credential/session lifecycle; do not add a cosmetic password field with no authentication. Collect only the personal details the product actually needs. Use explicit Country → Province / State → City selection instead of automatic geolocation. Switching a parent clears its children; incomplete selections cannot be applied. Country and region codes are passed to the existing weather flow, while the UI displays full names.

Define whether profile deletion keeps, exports or deletes notes/tasks; the UI must show that consequence and ask before destructive deletion. Do not silently cascade user-content deletion. Coordinate ownership migration for existing single-user records before adding user-specific queries.

Expose the active profile through a view model so the shell greeting and weather can refresh on create/update/delete. The onboarding form should appear only if no stored profile exists. Profile reset in the current preview clears session values only.

### Todo owner

Existing task CRUD works through `TaskDataAccessInterface`; extend the task story for deadlines and reversible completion.

#### Creation date and newest-first ordering

The requested presentation is **newest-created first**, with **Created · yyyy-MM-dd**
under each task title. The frontend currently reverses the existing oldest-first task
list without changing the storage/use-case ordering. Renaming, completing, searching
and filtering must not move a task according to its last edit time. Selection remains
attached to the task ID.

The current `Task` entity and SQLite `task` table have no creation timestamp;
`creation_order` is only an ordering key, not a date. As requested, this iteration
does not change the Todo backend. The view temporarily records the local date of a
successful **My day → Add** event or confirmed Agent creation callback. That date stays stable during this workspace session
and is not persisted. Tasks loaded from storage show **Created · Date unavailable** unless the view already knows
their date. Do not substitute the load date, today's date, a UUID-derived value, or a
migration date for an unknown historical creation date.

The Todo owner should provide:

- A nullable `createdAt` timestamp in `Task` or a shared task output DTO, with a stable
  creation time captured once by the create use case for both manual and Agent creation.
- A nullable SQLite `created_at` field and a non-destructive migration. Existing rows
  retain their IDs/order and an unknown date unless there is reliable historical evidence.
- Creation time in add/list/edit/complete outputs. Renaming or completing must preserve it.
- A documented ordering contract. If the backend changes to newest-first, remove the
  frontend reversal in the same integration change to avoid reversing twice. Keep
  `creation_order` as a deterministic tie-breaker and preserve legacy-row ordering.

Once the field is available, replace `TodoPanel.createdDates` with that output field and
format its instant in the user's display time zone. Keep the unknown-date fallback for
legacy records. Verify manual and Agent creation, restart persistence, same-day ordering,
editing/completion without reorder, combined filters, and migration of existing tasks.

#### Deadlines and completion

```text
Task details: id, title, completed, dueAt?, completedAt?, createdAt, updatedAt
SetDueDate(taskId, instantOrNull) -> updated task
SetTaskCompletion(taskId, completed) -> updated task
```

Keep the existing task IDs/order and migrate existing rows without losing data. A missing deadline means no deadline, not midnight. Persist UTC instants and use the profile's IANA time zone for display and input. The current UI prototype uses the machine's local time; define DST overlap/gap behavior in the final use case. Capture completion time atomically when completion changes to true; repeated completion must not change it. Reopening clears completion time. Existing completed rows should keep unknown completion time unless reliable history exists.

The agreed mood rule uses **completion time**, not the time the list is rendered:

| Condition | Presentation |
| --- | --- |
| `completedAt <= dueAt` | Happy face / “Completed on time” |
| `0 < completedAt - dueAt <= 24 hours` | Neutral face / “Completed within 24 hours after due date” |
| More than 24 hours late | Sad face / “Completed over 24 hours late” |
| Missing due/completion time or incomplete task | No completion mood |

Return deadline and completion fields in list and mutation results so both UI and Agent actions refresh consistently. Decide whether editing a deadline after completion recalculates the mood; the prototype does so. Task deletion should remove dependent deadline metadata, not leave orphan UI records.

Acceptance: date CRUD survives restart; clearing dates works; exactly-on-deadline and exactly-24-hours-late boundaries are tested; marking complete through Agent updates the same row; existing rows survive migration; reopening and deletion are supported consistently.

### Notes/folder owner

Keep existing note CRUD. Add stable-ID folders and a note-to-folder association, independent of tags and display names.

The frontend now supports arbitrary nested folders in session state. Each folder has
an immutable ID and parent ID; names need only be unique among siblings (case-insensitive).
Renaming an ancestor keeps descendants and note membership intact. The view lists only
direct child folders and directly contained notes; All notes remains a global view.
Single-click or Enter opens a folder and shows only its children, the path identifies
the current location, and Back returns
one parent level. New folders and newly saved notes belong to the current location.
Move-note choices show full paths to distinguish same-named folders. Dragging a note
onto a visible child moves it there. The current-folder name shows the full path on hover.
Deleting a folder confirms subtree removal and moves all descendant notes to Unfiled;
notes themselves must never be deleted by this operation.

The backend owner must persist parent IDs and note membership, reject missing parents
and cycles on any reparent operation, and implement subtree deletion plus unfiling in
one transaction. Return stable IDs and parent IDs on list/create/rename. Test nested
restart restoration, sibling-name validation, ancestor rename, deep navigation, moving
notes to nested destinations, and subtree deletion without note loss. There is no
folder-reparent UI in this iteration. This remains session-only until those contracts land.

```text
Folder: id, userId?, name, parentId?, createdAt, updatedAt
CreateFolder(name, parentId?) -> Folder
ListFolders() -> folders
RenameFolder(folderId, newName) -> Folder
MoveNote(noteId, destinationFolderIdOrNull) -> updated note
ListNotes(query, tag, folderIdOrNull) -> notes
DeleteFolder(folderId, keepNotes=true) -> outcome
```

The first UI supports flat folders. Nested folders are optional later; if implemented, reject cycles. “All notes” is a virtual view and “Unfiled” means no folder. Neither should be an ordinary deletable folder. Folder deletion defaults to moving notes to Unfiled. Define uniqueness/case rules and handle concurrent rename/delete/move conflicts explicitly. Use IDs rather than names for persisted membership. Treat drag/drop and **Move to…** as two callers of the same move use case; update the UI only after success and preserve the previous location on failure.

Acceptance: folder create/read/rename/delete and note moves survive restart; folder rename preserves members; deletion preserves note content/tags; dirty edits remain intact; search/tag/folder filters compose; failed moves do not disappear notes.

### Notes/attachment owner

Replace local file references with managed attachments when implementing durable image storage. The current image insertion deliberately does not create a new persistence backend.

```text
Attachment: id, noteId, originalName, mimeType, byteSize, width, height, localReference
ImportImage(noteIdOrDraftId, sourceFile) -> Attachment
ListAttachments(noteId) -> attachments
UpdateImageDescription(attachmentId, description) -> outcome
ReplaceImage(attachmentId, sourceFile) -> Attachment
RemoveImage(attachmentId) -> outcome
ResolveImage(attachmentId) -> readable local resource
```

Copy validated image bytes into an app-managed location, preserving references when the source moves. Use generated IDs, reject traversal paths, cap byte/pixel dimensions, and validate actual image format. Define draft attachment cleanup and transaction/rollback behavior when note save fails. Removing a reference should not delete shared image bytes still referenced by another note. Never delete the user's original file. Decide how exports package images and how imports rebuild references. Frontend should receive image references, not storage implementation details.

Acceptance: chooser/drop/paste produce equivalent attachments; restart and moving the original file do not break managed images; replace/remove updates previews; oversized/corrupt images show an error without damaging the draft; save failures do not leave unbounded orphan files.

### Weather owner

The shell passes the active location through `WeatherController` and `GetWeatherInputBoundary`. The presenter exposes this compact DTO alongside the table rows.

```text
WeatherSummary: location, temperatureC, conditionCode, conditionText,
                forecastDate, fetchedAt, valueKind
```

The header displays the daily average for the first available local forecast date.
The provider's primary weather code selects the icon. The detail window can query
another city while the header keeps the active profile's weather.

The Profile owner can call `MainFrame.applyActiveProfile(name, city, regionCode, countryCode)`
on the EDT after loading the profile and before showing the frame, and again on
updates or deletion. Empty location fields clear the weather display. The current
profile form remains session-only until the Profile owner supplies persistent storage.

A profile change clears the old display immediately. While a request is running,
only the latest requested profile is kept. Superseded successes and failures are
ignored by the panel. Provider errors clear the forecast for the failed query.
There is no offline cache, expiry interval or stale-result fallback.

### Agent owner

Keep Agent as an on-demand assistant, not a main navigation tab. Keep note-aware context, quoting, streamed replies and tool confirmations. New user/folder/deadline/attachment capabilities should call each owner's use-case boundary, not write their tables directly. Agent creation drafts can now attach a session-only deadline, but existing task listing/editing tools do not read or update that metadata. Session-only folders and profile values remain outside the assistant's tools. Do not claim durable scheduling or reminders until their use cases exist.

Both chat windows now review `add_task` and `create_note` calls in an editable card
inside the conversation area. Task drafts expose the name and optional due date/time; note drafts expose title,
Markdown and comma-separated tags. **Confirm & create** submits the edited fields to
the existing tool, then displays its actual save result. **Discard**, clearing the chat,
or hiding it before confirmation cancels the pending draft. Hiding a chat after confirmation
does not undo an in-progress save. Drafts are not persisted before confirmation.

Draft cards omit the explanatory paragraph and the initial review instruction.
Date calculations and the date-only convention are available in the due field's
hover tooltip. Validation errors and actual creation/discard outcomes remain visible.

`AgentInputData` carries a request-scoped `AgentCreationReview`; `AgentController` has
an overload to supply it. `AgentInteractor` rejects creation without a review handler,
keeps original tool/call IDs, and reuses a creation result if the same call ID repeats in
one request. Discarding blocks further creation attempts in that request. The review waits
on the Agent worker, leaving Swing responsive. `ChatCreationReview` and `AgentDraftCard`
provide the view implementation. Confirm is disabled immediately to prevent double submission.
Failed drafts remain readable for copying; they never display a success state. No ratings
are collected. Existing update/delete flows retain their current behavior.

Task intent extraction must separate **what to do** from **when to finish**. For example,
“finish reviewing CSC 236 two days before my exam” should propose the name **CSC 236 review**
(or **CSC 236复习** for a Chinese request), with the computed deadline in `dueAt`, never
inside the title. Preserve course codes and ask about ambiguities. Establish the exam's
date/year before calculating a relative deadline; unknown dates require a follow-up question,
not a guessed date. Date-only deadlines use 23:59 local time, explicitly explained in the
due field's tooltip and editable before confirmation. An exam on 2026-12-20 therefore yields 2026-12-18
23:59 when no clock time is requested. This is a completion deadline, not a reminder.

`AgentTaskDraft` extends the Agent-facing `add_task` schema with optional `dueAt` and
`timingNote` fields. The existing Todo tool and database are unchanged. On confirmed,
successful task creation, `ChatCreationReview` uses the returned task ID to forward the
edited deadline to `TodoPanel.applyAgentTaskDraft`, wired for both chat windows in
`MainFrame`. Invalid dates block confirmation; clearing the field removes the proposed
deadline. Discard and creation failures never apply a deadline. This callback also records
the new task's session creation date. The final reply is told that deadline metadata is
session-only. The Todo owner must replace this bridge with atomic title/deadline persistence
and return dates in all outputs; remove the temporary metadata path during that integration.

Each Agent interactor retains the most recent four conversation turns (up to 4,000
characters per message) in memory so an answer such as an exam date can resolve the
previous question without depending on semantic-memory retrieval. Requests include the
machine's current local date/time and zone for relative-date interpretation. Clearing the
conversation clears this context as well as the visible transcript; switching note context
while idle clears that note assistant's context. These actions do not delete persisted
memories. Persistent memory deletion needs a separately named use case and confirmation.
Busy requests should not be cleared mid-stream. Authentication and private user data access
must be scoped before multi-user support ships.

## Integration sequence

1. Each owner agrees on their DTOs and use-case contracts; keep the existing constructors or add compatible overloads.
2. Implement storage and migrations inside that feature's data-access boundary, with tests against temporary databases.
3. Expose outputs through the feature's presenter/view model, including validation and storage failures.
4. Replace the corresponding `WorkspaceSession`/profile prototype with controller calls. Remove “session-only” wording only after restart tests pass.
5. Update composition in `AppBuilder` as a separately reviewed integration change. The frontend redesign does not alter its backend wiring.
6. Connect Agent tools only after the domain operations are verified.
7. Update this status table and `data-access.md`; submit owner-authored PRs without changing another teammate's attribution.

## Verification

Run from the repository root:

```sh
mvn -Djava.awt.headless=true test
mvn -Djava.awt.headless=true -DlocalSearchTests=true test
mvn compile exec:java
```

For visual verification use a desktop environment or IntelliJ's `app.Main` run action. Automated headless tests do not prove native drag/drop or window placement. Reload Maven in the IDE after adding FlatLaf.

Manual acceptance checklist:

- Initial view is My day. Only My day and Notes appear in primary navigation.
- Profile can be deferred, edited and reset without deleting notes/tasks; location updates weather through the existing provider.
- Task create/read/edit/delete still persists. Checkbox/Space marks completion; completed titles are muted and crossed out. Date edits/clear are available without pretending to persist.
- Notes CRUD/search/tags/save/diff/dirty-draft behavior remains intact.
- Folder create/rename/delete and drag/move controls work; deleting a folder preserves notes.
- Image chooser/drop/replace/description/remove update the draft and preview; saving uses existing note persistence.
- Assistant opens only on request and remains usable alongside the note editor.
- Empty lists, provider failures and missing API configuration display actionable states; no fake weather or completion history appears.


## Rubric follow-up: Agent settings boundary

The Agent configuration controller now depends on `AgentSettingsInputBoundary`.
`AgentSettingsInteractor` owns normalization and default-model selection and depends
on `ModelConfiguration` and `AgentSettingsDataAccess`. `OpenaiClient` and `AppSettings`
implement those ports; `AppBuilder` provides only the required wiring change.
Saving persists first; a storage failure leaves the active connection unchanged.
The view handles the failure through its existing settings error dialog.

This change concerns Agent connection configuration, not user profile persistence.
No Todo, Notes, Weather, Calendar backend, entity, or database schema is changed.
The remaining folder/date business rules in `WorkspaceSession` are explicitly
tracked as owner handoff work in `architecture.md`; they are not claimed as resolved.
