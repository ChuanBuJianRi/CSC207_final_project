# StudyDesk Team Contract

**Course:** CSC207H1F 20269 — Software Design  
**Tutorial / group:** TUT0201, Group 05 — BA2210 Project Groups  
**Prepared by:** Yiyang Gao (`ChuanBuJianRi`), Kai Zang (`zangkai233`), Weichun Zhang (`wzutoro`), Heyuan Liu (`yaakov-lio`), Brian Zu (`Friedforks`)

**Status:** Agreed by all five team members on December 3, 2026.

## Purpose

This contract sets out how we will work together on StudyDesk and the course's collaborative activities. We aim to deliver a working application, share responsibilities fairly, and make sure every member understands and can explain their contribution. We will raise problems early, respect each other's time, and help teammates when work becomes blocked.

The responsibilities below follow the project's current module assignments. The team adopted these collaboration rules on December 3, 2026.

## Team Members and Responsibilities

| Member | GitHub username | Module | Primary responsibility |
| --- | --- | --- | --- |
| Brian Zu | `Friedforks` | Notes | Note creation, editing, organization, and retrieval; the module's use cases, interface adapters, and view integration. |
| Heyuan Liu | `yaakov-lio` | Todo | Task creation, planning, completion, and deletion; the module's use cases, interface adapters, and view integration. |
| Yiyang Gao | `ChuanBuJianRi` | Agent | Study-assistant conversations, tool coordination, and reviewed note/task creation; the module's use cases, interface adapters, and view integration. |
| Zang Kai | `zangkai233` | Weather | Forecast retrieval and presentation; the module's use cases, interface adapters, and view integration. |
| Weichun Zhang | `wzutoro` | Calendar | Event creation, listing, and deletion; the module's use cases, interface adapters, and view integration. |

Module ownership means taking responsibility for delivery and coordination. Shared interfaces, persistence, application assembly, and cross-module features require discussion with the affected members. We will record changes to ownership when work is reassigned and credit the people who implement, test, or review it.

## Team Norms and Expectations

### Communication

- Use GitHub Issues and pull-request discussions to record tasks, blockers, design decisions, and review feedback. If the team chooses a separate group-chat platform, summarize decisions affecting the project in GitHub so they remain accessible.
- Acknowledge project messages and review requests within 24 hours. If a full answer needs more time, give an expected response time. Notify the team in advance when unavailable.
- Report an expected missed deadline, absence, integration problem, or change to a shared interface as soon as it becomes known. State what is affected and what help or revised plan is needed.
- Listen without interrupting, give every member a chance to contribute, and ask for clarification before assuming intent. Critique code and proposals respectfully, using specific examples rather than personal remarks.

### Meetings and Preparation

- Hold a short weekly project check-in at a time agreed by the team. Arrange additional integration or rehearsal sessions when needed.
- Before each check-in, prepare a brief update: completed work, next steps, and blockers. Record decisions, action owners, and target dates in an issue or pull request.
- Attend agreed meetings and course activities on time. If unable to attend, notify the team, provide an update, and read the recorded outcomes afterward.
- Complete individual preparation before readiness assurance tests and in-class group work. Each member should be ready to explain their reasoning and participate in the discussion.

### Planning and Workload

- Give each task an owner, an agreed deadline, and a clear description of what completion means. Break large features into smaller changes that can be reviewed and integrated.
- Aim to finish submission-related implementation at least 48 hours before the course deadline, leaving time for review, integration, and demonstration. Agree on a realistic alternative when the available time is shorter.
- Consider both the size and difficulty of tasks when dividing work. Raise workload concerns early and agree on any reassignment with the affected members.
- Ask for help when blocked. A blocker report should include what was attempted and what is needed to continue; it should not wait until the deadline.

### Code, Review, and Integration

- Develop changes on a branch and open a focused pull request describing the behavior changed and the checks performed. Request review from another member before merging into `main`.
- Discuss shared-interface, database-schema, or dependency changes with affected module owners before implementation. Keep business rules in use cases and external-service details in data-access implementations.
- Run checks appropriate to the change. Before merging application changes, run `mvn -Djava.awt.headless=true clean verify`; run the optional local-search checks when changing that functionality and the assets are available. Report skipped checks and unresolved failures explicitly.
- Address review feedback and resolve merge conflicts without discarding another member's work. Reviewers should explain requested changes and distinguish required fixes from suggestions.
- Update the README or relevant documentation when behavior, configuration, or setup changes. Keep API keys, personal runtime data, and generated local-search assets out of commits.
- Each member must understand the work they submit, acknowledge external sources, and follow the course's rules on collaboration and tool use.

## Decision Making

We will first discuss options and try to reach consensus. Routine choices within a module can be made by its owner when they preserve agreed interfaces and requirements.

For a project decision that remains unresolved, document the options and give all five members an opportunity to respond. A majority of the full team—at least three members—can decide routine project questions. Changes to this contract require confirmation from all five members. Reassigning work or changing a member's deadline also requires discussion with that member.

Record the decision, its reason, and any follow-up tasks in GitHub. Course requirements take precedence over team preferences; unclear requirements should be checked with the TA or instructor.

## Conflict Resolution

1. The affected members discuss the issue calmly, describing the specific behavior or technical disagreement and its impact.
2. Each person has an opportunity to explain their perspective. Use code, task records, and agreed expectations to clarify the facts.
3. Agree on a practical next step, an owner, and a time to check progress. For a technical disagreement, compare alternatives against requirements and tests.
4. If the issue remains unresolved, involve the rest of the team. Seek guidance from the TA or instructor when the team cannot reach a workable resolution or a concern needs their support.

Disagreements must not lead to personal attacks, exclusion, or removal of another member's work without discussion.

## Accountability

Each member is responsible for completing their assigned work, reporting progress honestly, reviewing teammates' changes, and participating in integration and presentation preparation. Completing a feature includes checking its behavior and documenting any limitations, not only writing the code.

If a commitment is missed, the member should explain the blocker and propose a revised plan. The team will first offer support and adjust the plan where reasonable. Repeated missed commitments or communication problems should be documented factually and discussed with the member; unresolved concerns can be taken to the TA or instructor.

Contribution records and peer evaluations should reflect actual implementation, testing, review, documentation, and coordination. Each member prepares their own reflection and can explain their module's path from the UI through the use case to storage or an external service.

## Agreement and Revisions

These terms take effect on December 3, 2026, following agreement by all five members. Proposed revisions should be discussed in a pull request and acknowledged by every member before adoption. The adopted contract applies for the remainder of the course.

The typed names and dates below record the team's agreement, as confirmed by Yiyang Gao on December 3, 2026.

| Member | Typed signature | Date |
| --- | --- | --- |
| Brian Zu | Brian Zu | 2026-12-03 |
| Heyuan Liu | Heyuan Liu | 2026-12-03 |
| Yiyang Gao | Yiyang Gao | 2026-12-03 |
| Zang Kai | Zang Kai | 2026-12-03 |
| Weichun Zhang | Weichun Zhang | 2026-12-03 |
