# Desktop workspace behavior and remaining work

This document describes the durable workspace iteration on main `67de8af`.
It supersedes the earlier session-only folder, task-date and profile prototypes.
The project owner authorized changes across modules for this integration. Existing
story ownership remains in [specification.md](specification.md); implementation
changes do not reassign a teammate's contribution. Todo planning builds on this
workspace and keeps the same task IDs, deadlines and completion rules.

## User workflows and saved state

| Area | Workflow | Persistence |
| --- | --- | --- |
| Local profile | First launch → enter a display name and optional Country → Region → City. User menu → Edit profile & location or Clear saved profile. Continue as guest defers setup without prompting on each restart. | SQLite restores name/location. Clear removes only the profile; notes, tasks and folders stay. This is a local workspace, not account authentication. |
| Navigation | My day or Notes. | The last page is restored. |
| Task creation | Type a name, optionally choose Set due date, then Add. | Creation time and deadline save with the task in one insert. Failed saves retain the entered title and pending deadline. |
| Task editing | Edit the title, set or clear the deadline in Details, or use Complete or Reopen. Checkbox/Space applies to the selected task. Delete asks for confirmation. | Dates and completion state persist. Repeated completion preserves the completion instant; reopening clears it. Editing does not change creation time/order. |
| Task search/order | Search title or filter by tag. Filter by status or choose Today, Upcoming, Overdue, or Completed. Sort by Newest, Oldest, Title A–Z, Due soonest, or Priority. | Status filter and sort restore. Search text, tag, and date views last for the current session. Unknown dates sort after known dates. Ties retain creation order appropriate to the selected sort. |
| Task planning | Select a task and open Details to edit planned start and finish, estimate, deadline, priority, tags, or notes. Choose Start to record when work begins. | The plan saves with the existing Todo deadline. Actual start and completion survive restart. The list shows a countdown to the deadline or planned finish. |
| Notes | Left library shows folders and notes in one scroll area. New note → edit title/Markdown/tags → Save. Search and tag filters combine with the selected folder. Sort by Recently edited, Newest created, or Title A–Z. | Content/tags and sort restore. Sorting preserves selection by note ID. |
| Folders | Click or Enter to open; Back returns one level. Only direct children appear, including at the root. Right-click a folder to rename it, or drag it onto another folder. Right-click a note to rename it or Move up one level; More → Move to folder also remains available. | Hierarchy and membership persist. Moving a folder preserves its subtree and notes. Same-name destination conflicts and cycles are rejected. Deleting a subtree moves its notes to the root. |
| New note in folder | Enter a folder and choose New note in the left library. An empty Untitled note is saved and opened immediately; active search/tag filters clear. | Content, tags and membership commit together; an invalid/missing destination rolls back the new note. Subsequent edits need Save. |
| Note tags | Tags opens a scrolling checkbox list. Select several without Ctrl; add new tags with Add/Enter, deselect with a second click, and close with Done. | Tags save with the note and restore when reopened. Existing tags from all notes remain available regardless of active filters. |
| Unsaved notes | Switch note/folder, create another draft, or close the workspace. | Save / Discard / Cancel. A failed save keeps the draft and prevents navigation. No automatic crash recovery is claimed. |
| Assistant task draft | Review/edit name and optional local deadline, then Confirm & create. | Title and deadline save together through the Todo use case. UI callback refreshes the list. Discard creates nothing. |
| Weather | Saved profile is loaded before the shell opens; profile changes publish the new location after successful save. | Profile persists. Forecasts remain fetched on demand, with existing stale-result protection. |
| Images | Images → Insert / Manage, or drag an image into Markdown. Inserting opens Preview; images fit its width proportionally as the divider changes. | Markdown stores a link to the original file. Image bytes are not imported into managed storage. |

Profile clearing preserves the explicit guest/onboarding choice. Editing a profile
again is always available from the user menu. A location may be empty, but partial
location selections are rejected. Local time input/display uses the machine's time
zone. Creation, deadline, and actual start and completion are stored as UTC
instants. Planned start and finish retain their local calendar values. Profile
location does not change the machine's display zone.

## Task dates and completion timing

`Task` has nullable `createdAt`, `dueAt`, and `completedAt`. Historical timestamps
are never inferred from load time, UUIDs or migration time. The UI displays
“Date unavailable” when a legacy creation date is unknown.

| Completion time relative to due time | Indicator |
| --- | --- |
| At or before deadline | Completed on time |
| After deadline, at most 24 hours late | Completed within 24 hours after due date |
| More than 24 hours late | Completed over 24 hours late |
| Missing date/completion time, or incomplete task | No timing indicator |

Changing the deadline recalculates this indication from the persisted completion
instant. Reopening clears the completion instant; subsequent completion records a
new one. Pending tasks always precede completed tasks, including immediately after
completion or reopening. Within each group, newest/oldest use creation instants
with stable storage order for ties; legacy unknown dates follow dated tasks.
Deadline sorting places undated tasks last within each group. No reminder or
notification is scheduled.

## Architecture and failure guarantees

- Entities own task timing and folder hierarchy/naming rules.
- Profile, preference, folder and task-detail interactors depend on narrow ports.
- Controllers expose results to views; no Swing view imports a concrete DAO or JDBC.
- Sort strategies live in interface adapters. UI listeners select a strategy rather
  than manipulating persistence order.
- `AppBuilder` injects SQLite adapters and restores profile/preferences before use.
- Profile/controller state changes only after save succeeds. Folder moves publish
  after the repository commits. A failed destination assignment preserves existing
  membership; a failed new-note assignment rolls back content and tags too.
- Database schema 4 adds task planning columns to the existing workspace schema.
  Migrations preserve saved tasks and notes, can run repeatedly, and refuse
  newer unknown schemas.

Small local database calls still run synchronously. A lock can pause the Swing
thread until the configured timeout. Moving these calls to serialized workers with
explicit loading/error states remains a responsiveness improvement, not a claim
made by the current implementation.

## Verification

`mvn -Djava.awt.headless=true clean verify` includes dependency-boundary checks and
regressions for profile clear/save failures, saved preferences, populated-schema
migration, note/folder transactions, deep navigation, sort selection, and task
completion/reopening. Temporary SQLite databases are reopened through fresh
adapters to verify durability. Agent draft tests now verify the persisted deadline,
rather than a frontend-only callback. See [quality.md](quality.md) for recorded results.

## Remaining product work

- Calendar has use cases but still needs a concrete store, shell navigation and
  full UI integration. It is not presented as a finished module.
- Image attachments refer to original files. Managed copies need import/cleanup
  transactions and a migration policy before claiming movable attachments.
- Unsaved drafts and visible chat transcripts do not survive a crash/restart.
  Saved notes, tasks and semantic memories do. These are different storage features.
- Authentication, multiple isolated accounts, cloud sync and reminders are outside
  the confirmed local-profile scope.
- Model and weather availability depend on configured external providers. Local
  fixtures verify adapters but do not guarantee a live provider response.
- Existing large UI/client classes and style warnings remain documented debt.

Keep these limitations visible during review. A passing test suite is evidence for
covered behavior, not a claim that the application is flawless.
