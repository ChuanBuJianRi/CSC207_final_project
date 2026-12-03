# Final delivery checklist

This is the team's remaining work after the 2026-12-01 integration and cleanup.
Module leads follow the confirmed assignments in [README](README.md). Shared tasks
need a coordinator agreed by the team. Check an item only after recording its result.

## Completed preparation

- [x] Document 18 user stories: Agent 4, Todo 4, Notes 4, Weather 3, Calendar 3.
- [x] Map stories to use cases, module leads, actual code, and acceptance scenarios.
- [x] Integrate Calendar creation, month/day browsing, confirmed deletion, and SQLite storage.
- [x] Replace the local-search Python setup with `database/SetupLocalSearch.java`.
- [x] Archive course PDFs/templates, old process/handoff documents, the unfilled
  team-contract template, the diagram-generation script, and the duplicate logo.
- [x] Retain source, tests, runtime resources, setup instructions, architecture,
  specification, API/data contracts, and verification evidence in the deliverable.

The local archive is `.local-archive/delivery-2026-12-01/`, excluded by Git. Its
manifest records original paths and checksums. It is not needed to build or run
StudyDesk. Secrets, runtime data, model downloads, IDE files, and build output are
also excluded. The actual logo remains in `src/main/resources/view/branding/`.

- [x] Verify the cleaned source snapshot: 391 tests passed, 0 failures/errors/skips,
  8 architecture rules passed; Checkstyle 0 errors / 586 warnings.
  See [delivery evidence](docs/quality-evidence/2026-12-01-delivery.json).

- [x] Verify the December 3 updates with 22 additional regression tests:
  437 tests passed, 0 failures/errors/skips, including real local-search tests
  and 8 architecture rules; Checkstyle 0 errors / 708 warnings.
  See [latest regression evidence](docs/quality-evidence/2026-12-03-regression.json).

## P0 — Before accepting the final branch

- [ ] **Upload coordinator:** push the prepared delivery branch and open a PR
  against `main`. The 2026-12-01 automated upload was blocked by the session's
  GitHub approval policy; no remote branch or PR was created by that attempt.
- [ ] **Each module lead:** review the final PR and the changes affecting their
  module; record actual feedback and any resulting fixes. Do not treat the module
  assignment or this integration commit as proof of individual authorship.
- [ ] **Team coordinator:** merge the reviewed PR after the required checks pass;
  record its link and the accepted commit. Uploading a branch does not complete review.
- [ ] **All members:** launch the accepted version on the presentation computer
  using the README. Verify navigation, window layout, dialogs, and error messages.
- [ ] **Brian Zu / Heyuan Liu / Weichun Zhang:** create a note, task, and calendar
  event; close the application; reopen it; show that all three records remain.
  Also demonstrate cancelled and confirmed deletion without affecting other records.
- [ ] **Yiyang Gao:** configure the presentation model endpoint and downloaded
  local-search assets. Demonstrate a note question, an edited creation draft,
  successful creation, and discarding a second draft. Record provider/model and
  date of the successful live check without including credentials.
- [ ] **Zang Kai:** demonstrate a live forecast for a valid location, an invalid
  location error, and reuse of the saved profile location after restarting.
  Record the date and result without including credentials.
- [ ] **Each member:** reproduce their acceptance demonstration from
  [the specification](docs/specification.md) and report any failure before the demo.

## P1 — Presentation and course evidence

- [ ] **Team:** confirm the rubric version and project-scope approval with course
  staff; retain the actual approval/reference rather than assuming it from the code.
- [ ] **Team:** prepare slides covering the user problem, MVP, API usage,
  persistence, Clean Architecture, design decisions, and quality process.
- [ ] **Team:** assign speaking sections to all five members and rehearse within
  the 15-minute presentation limit. Prepare sample data before the demonstration.
- [ ] **Each member:** explain one complete flow from UI action through controller,
  interactor, data/API boundary, presenter, and UI update using the actual code.
- [ ] **Team:** explain at least two SOLID principles in depth, an implemented
  pattern beyond the starter code, and a concrete extension example. Check course
  material before claiming a pattern was not presented in class.
- [ ] **Team:** show the Checkstyle/test evidence and one real PR review/fix cycle.
  Warning cleanup can continue incrementally; do not describe the code as warning-free.
- [ ] **Each member:** collect links to their own meaningful merged PRs, commits,
  reviews, and completed use case for the individual contribution reflection.
- [ ] **Team:** review the completed [team-contract proposal](TeamContract.md)
  in the repository root, confirm the collaboration rules, and record each
  member's acknowledgement. Team agreement is still pending.
- [ ] **Each member:** submit the reflection (up to one page) and peer evaluation.
  The supplied course document states December 8, 2026, end of day; check subsequent
  course announcements for any changes and follow the stated submission channels.

## P2 — Optional improvements after delivery blockers

- [ ] Move remaining synchronous Notes/Todo/settings storage calls off the Swing
  event thread, with explicit loading/error states and regression tests.
- [ ] Reduce large view classes and address Checkstyle warnings in focused PRs.
- [ ] Consider managed image copies, draft recovery, or restored chat transcripts
  only if the team agrees on the additional scope.
- [ ] Consider event editing, recurrence, reminders, and explicit time-zone support
  only as future features; the current Calendar supports local-time create/list/delete.

## Recording completion

For each completed item, add the PR/commit or evidence location, verifier, date,
and observed result. The latest automated results are in [quality.md](docs/quality.md).
Do not include API keys, personal database content, or fabricated approval/review records.
