# Quality checks and verification evidence

## Reproduce the checks

Use JDK 11+ and Maven 3.9+. The standard suite does not require live API keys,
a database server, or downloaded embedding assets:

```sh
mvn -Djava.awt.headless=true clean verify
mvn checkstyle:checkstyle
```

After installing the local-search assets, include the real E5/sqlite-vec tests:

```sh
mvn -Djava.awt.headless=true -DlocalSearchTests=true clean verify
```

For an asset directory outside this checkout, add `-DlocalSearchDir=/absolute/path`.
Tests use temporary databases and synthetic memories; they do not migrate the
user's actual notes database or validate live model/weather availability.

## Standard verification: 2026-12-06

The local run on `main` at commit `26bd053` used Temurin Java 11 and
`mvn -o --batch-mode --no-transfer-progress -Djava.awt.headless=true clean verify`.
Of **441 tests**, **434 passed**, including **8 architecture checks**. All
**7 skipped tests** belonged to the optional local-search suite. There were
**0 failures or errors**. Checkstyle checked **308 Java files** with **0 errors
and 0 warnings**.

Earlier the same day, the standard run at `2ad65f8` had the same test totals
and reported 708 Checkstyle warnings. [PR #41](https://github.com/ChuanBuJianRi/CSC207_final_project/pull/41)
resolved those warnings before the run at `26bd053`.

## Local-search regression verification: 2026-12-03

The working tree on that date passed `clean verify` with local-search tests enabled:
**437 tests, 0 failures, 0 errors, 0 skipped**, including **8 architecture rules**.
Checkstyle reported **0 errors and 708 warnings**. The seven optional tests used
the installed E5 model and sqlite-vec extension with temporary databases.
[Machine-readable regression evidence](quality-evidence/2026-12-03-regression.json)
records the command, suite results, and limitations.

This update adds 22 regression tests:

| Area | Added tests | Behavior covered |
| --- | ---: | --- |
| Shared Calendar/My day tasks | 4 | DST-gap rejection without partial writes; deadline/plan precedence without mutating saved precision; end-only plans and independent IDs; completion/reopening through Calendar |
| Legacy Event migration | 2 | Transaction rollback and retry after an injected write failure; repeated ID collisions without overwriting existing tasks |
| Time selection | 2 | Whole-hour normalization, preserving untouched detail values and date-only input, midnight/year-end boundaries |
| Fast-mode transport | 5 | OpenAI/Claude fallback retains images and authentication; no retry for auth/rate/server or unrelated validation errors; one-retry limit; no replay after streamed output |
| Notes assistant images | 3 | Image-only requests include note context and Medium effort; failed requests restore drafts; switching notes clears attachments and quoted context |
| Attachment validation | 3 | Immutable payloads; aggregate byte/count limits; invalid types and empty/oversized payloads |
| Image file transfer | 3 | PNG/JPEG file-list imports; atomic failure for mixed valid/invalid files; clearing during preparation discards stale attachments |

Swing interaction tests run headlessly on the event-dispatch thread. File transfer
uses Swing's transfer handlers; it does not establish native OS drag-and-drop or
clipboard integration. Model transport tests use local HTTP fixtures. Native UI,
live provider availability, and hosted CI remain separate verification tasks.
The new tests passed without production-code changes in this update.

## Delivery snapshot verification: 2026-12-01

The cleaned source snapshot, prepared on remote main `6d7035f`, passed full
`clean verify` with **391 tests, 0 failures/errors/skips, 8 architecture rules,
and Checkstyle 0 errors / 586 warnings**. It used the installed local-search
assets without copying credentials or user data into the checkout.
[Delivery evidence](quality-evidence/2026-12-01-delivery.json) records this run.
This run did not include a native desktop demo or live API checks.

## Recorded baseline: 2026-12-01 Calendar integration

| Check | Recorded result |
| --- | --- |
| Full suite including optional local-search integration | 391 tests; 0 failures, 0 errors, 0 skipped |
| Compiled-code architecture rules | 8 passed |
| Checkstyle | 0 errors; 586 warnings |
| Calendar UI | Offscreen rendering inspected; create/list/filter/delete interactions tested |
| Native desktop launch | Not verified: an independent empty JFrame also exited with code 134 in the execution environment |
| Live model/weather APIs | Not established by this run; adapter tests use local HTTP fixtures |

[Machine-readable Calendar evidence](quality-evidence/2026-12-01-calendar.json)
records the command, scope, and limitations. The 34 new Calendar tests cover
validation, storage failures, chronological order, duplicate IDs/titles, reopening,
version-4 migration, cancellation, draft preservation, and background execution.
This historical record is not a substitute for checking the accepted delivery commit.

Earlier dated records are retained for traceability:

- [Agent responsibility and extension checks, November 30](quality-evidence/2026-11-30-agent-solid.json)
- [Folder/image/branding checks, November 30](quality-evidence/2026-11-30.json)
- [Durable workspace checks, November 29](quality-evidence/2026-11-29.json)
- [Initial quality checks, November 28](quality-evidence/2026-11-28.json)

An earlier development record reported a successful live Agent smoke test without
identifying the exact provider/model. Do not infer that every provider was tested.
Record the actual provider, model, date, and outcome during presentation preparation.

## Style and architecture gates

Checkstyle runs in Maven's `validate` phase and inspects production and test Java.
Error-severity findings block the build. Warning-severity findings remain visible
in the XML/HTML reports; a successful build does not mean warning-free code.
Warnings include long lines, missing braces, wildcard/unused imports, multiple
statements per line, combined declarations, and missing final newlines.

The eight [architecture rules](architecture.md#automated-dependency-checks) check
layer dependencies and prohibit direct I/O inside Agent use cases and model codecs.
They do not prove every SOLID property, absence of all UI business logic, or complete
user-story coverage. Test counts are not code-coverage percentages.

## Reports and CI

- `target/surefire-reports/`: JUnit results, including architecture checks.
- `target/checkstyle-result.xml`: diagnostics at all configured severities.
- `target/reports/checkstyle.html` or `target/site/checkstyle.html`: readable report.
- [GitHub workflow](../.github/workflows/quality.yml): standard suite on PRs, main
  pushes, and manual dispatch, plus retained test/style reports.

Generated reports remain ignored. CI intentionally skips the seven optional native
search tests; the full local run checks them separately. A configured workflow is
not proof of a successful hosted run: inspect the actual run on the proposed commit.

## Review and acceptance

1. Link the affected story/use case from [the specification](specification.md).
2. Explain final behavior, error handling, and persistence changes in the PR.
3. Run the appropriate checks and report actual results and remaining limitations.
4. Update affected documentation and demonstrate save/reopen when storage changes.
5. Have another teammate review the change. Preserve real feedback and fixes.
6. Merge after the team's required checks and review are complete.

The [PR template](../.github/pull_request_template.md) prompts for these details.
An integration commit and the assigned module leads do not establish individual
contribution. Each member should retain their own actual implementation/review evidence.

## Delivery evidence still to collect

| Area | Evidence available | Remaining team action |
| --- | --- | --- |
| Specification | 18 user stories, confirmed module leads, use-case flows and acceptance scenarios | Each owner reviews and demonstrates their stories |
| Clean Architecture | Dependency, class and sequence diagrams; 8 dependency rules | Explain a real flow and justify remaining exceptions |
| SOLID/design patterns | Concrete principles, tool dispatch, provider strategies and extension examples | Check against starter/lecture content and rehearse the explanation |
| Quality | Automated tests, Checkstyle, CI configuration and dated results | Inspect hosted checks and retain a real teammate review/fix cycle |
| User experience | Headless interaction checks and offscreen rendering | Complete a native desktop demo and live API checks |
