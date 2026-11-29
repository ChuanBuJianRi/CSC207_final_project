## User story and behavior

Story/use case ID and lead:

Describe the user-visible problem and final behavior. Distinguish implemented behavior
from preview or planned work.

## Design

Explain affected boundaries, persistence changes/migrations, and any tradeoff.
Link the updated specification/diagram, or explain why it is unchanged.

## Validation

- [ ] Ran `mvn -Djava.awt.headless=true clean verify`.
- [ ] Recorded passed/failed/skipped test counts and the Checkstyle warning count.
- [ ] Added or updated meaningful tests for changed behavior and failure paths.
- [ ] Demonstrated save/reopen/restart for changed persistent data, if applicable.
- [ ] Checked the affected UI flow, if applicable.

Commands, results, and report/CI links:

## Documentation and review

- [ ] README, specification, architecture and handoff reflect this change.
- [ ] Existing warnings or incomplete features are disclosed rather than claimed fixed.
- [ ] A teammate other than the author reviewed the behavior and design before merge.

Reviewer and unresolved follow-up items:
