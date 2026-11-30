# Quality checks and review evidence

## Run the checks

Use JDK 11+ and Maven 3.9+. The standard suite does not require live API keys, a
running database server, or downloaded embedding assets.

```sh
mvn -Djava.awt.headless=true clean verify
mvn checkstyle:checkstyle
```

Checkstyle runs in `validate`, so it also runs during `mvn test`. `verify` compiles,
runs the JUnit/ArchUnit checks, and packages the application. The second command
creates the readable style report; it does not replace the build gate.

After installing the local model/extension assets using the database setup guide:

```sh
mvn -Djava.awt.headless=true -DlocalSearchTests=true clean verify
```

For a non-default asset directory, also supply `-DlocalSearchDir=/absolute/path`.
These integration tests use temporary databases and synthetic bilingual memories.
They do not need an embedding API and do not modify the user's notes database.

## Folder operations, image preview and StudyDesk branding: 2026-11-30

`clean verify` passed with **323 tests: 316 passed, 7 optional native-search tests
skipped, 0 failures/errors**. All five architecture rules passed; Checkstyle reported
0 errors and 628 warnings. Evidence: [machine-readable record](quality-evidence/2026-11-30.json).

New checks cover root-only note membership, note rename and repeated outward moves,
folder drag/drop validation, subtree persistence after reopening SQLite, and rejected
cycles/conflicts. Image checks load an encoded local filename, assert proportional
layout, inspect painted pixels from both sides of a large image, and verify that
file insertion opens Preview while invalid batches leave Markdown unchanged.
The 900 × 650 Notes layout was rendered with a 1600 × 800 image; the complete image
fits the preview column. Native OS drag gestures and live API calls were not exercised.

The supplied StudyDesk logo is bundled as a classpath resource. A headless Swing
render verified the sidebar wordmark fits its 162-pixel content width (149 pixels),
transparent icons load at all window sizes, and unsupported desktop integration
falls back without preventing startup. Native Dock appearance was not verified.

## Durable workspace verification: 2026-11-29

Base: main `67de8af`, plus local profile/preferences, task dates/reopening, sorting,
durable note folders, unsaved-note handling, pending-first task ordering, the unified
note library and multi-select tags. `clean verify` passed with **317 tests:
310 passed, 7 optional native-search tests skipped, 0 failures/errors**.
All five architecture dependency rules passed. Checkstyle recorded **0 errors and
600 warnings**; warning cleanup remains open. Evidence: [machine-readable record](quality-evidence/2026-11-29.json).

Tests reopen temporary SQLite stores, upgrade populated legacy task schemas, reject
newer schemas, verify folder-assignment rollback, profile failure preservation,
Agent deadline persistence, sort/selection restoration and Save/Discard/Cancel
navigation. Completion/reopening reorders tasks while retaining selection, and all
four sort strategies keep pending tasks first. Todo (including the colored date
card and AI assistant button) and nested Notes layouts were rendered and visually
inspected at 900 × 650. The redesigned note library, default-title creation,
source/preview layout and scrolling multi-select tag popup were visually checked.
Tests cover creating within a nested folder under active filters, cancelled creation,
tag selection by mouse/keyboard, tag limits and restoration after reopening SQLite.
Existing historical evidence below is retained separately; this run did
not repeat live provider calls or optional native-search tests, and does not claim
hosted CI or teammate review.

## Actual local verification: 2026-11-28

Baseline: latest fetched main `2789fbb` (merged PR #24), plus this quality/documentation
and Agent settings change. This record is local evidence, not a claim that a hosted
CI job or teammate review has already run.

| Check | Observed result |
| --- | --- |
| Ordinary headless test suite with Checkstyle | 280 total: 273 passed, 7 optional native-search tests skipped; 0 failures/errors. |
| Full headless `clean verify` with local-search tests enabled | **280 passed, 0 skipped, 0 failures/errors.** Includes real local E5/sqlite-vec retrieval and reopening storage. |
| Architecture boundaries | All 5 compiled-code rules passed. |
| Checkstyle | 0 error-severity findings; **469 warning-severity findings** remain. |
| Checkstyle negative probe, isolated temporary copy | An inserted empty statement caused `validate` to fail with `EmptyStatement`. |
| Architecture negative probe, isolated temporary copy | An entity field typed as concrete `AppSettings` caused the entity-dependency test to fail. |
| Diagram exports | Both SVGs rendered and visually checked; source generator included. |

The deliberately invalid probe files are **not** part of the project. Their purpose
was to verify that the gates detect violations, not merely pass the present code.
The new settings failure test also verifies that a rejected file write cannot
silently change active connection credentials.

API adapter tests use local HTTP fixtures. Passing them does not prove that every
remote service/model is currently available. Record an actual configured model
request and weather request during demo preparation. The earlier live Agent smoke
test is not a replacement for checking demo-day configuration.

## Checkstyle policy

`pom.xml` pins Maven Checkstyle Plugin 3.6.0 and uses the repository's `checkstyle.xml`.
Its default Checkstyle engine is 9.3, compatible with the project's Java 11 runtime.
Both `src/main/java` and `src/test/java` are inspected; resources and downloaded
models are outside this Java style check.

**Errors block the build:** tabs, mismatched outer type/file name, multiple top-level
classes, empty statements, inconsistent equals/hashCode declarations, switch
fall-through, and modifier ordering.

**Warnings expose existing cleanup:** long lines, missing final newlines, wildcard
or unused imports, missing braces, multiple statements on one line, and combined
variable declarations. These rules were designated warnings when introducing the
policy so that teammate-owned code is not silently rewritten. No source package is
excluded and the findings are not suppressed. Raise a warning rule to an error only
in a reviewed change after the team has addressed its backlog.

The Maven summary may say "0 Checkstyle violations" because the gate counts error
severity. **That does not mean warning-free code.** Use the XML/HTML report and this
severity breakdown when presenting results:

| Warning rule | Findings |
| --- | ---: |
| OneStatementPerLine | 227 |
| NeedBraces | 103 |
| LineLength | 62 |
| AvoidStarImport | 38 |
| NewlineAtEndOfFile | 23 |
| UnusedImports | 9 |
| MultipleVariableDeclarations | 7 |
| **Total** | **469** |

Recommended cleanup order: add braces and split multiple statements in changed
methods; remove unused imports and replace wildcard imports; then normalize line
length and final newlines. Feature owners should clean up their modules in small,
reviewable changes without altering behavior. This change does not claim all style
debt is resolved, and warning counts should be re-recorded after each cleanup.

## Reports and automation

- `target/checkstyle-result.xml`: all style diagnostics, including warnings.
- `target/reports/checkstyle.html`: readable report from `checkstyle:checkstyle`.
- `target/surefire-reports/`: per-suite JUnit results, including dependency checks.
- [quality-evidence/2026-11-28.json](quality-evidence/2026-11-28.json): portable summary
  of the full local run and Checkstyle severities, without machine-specific paths.

Generated `target/` output stays untracked. `.github/workflows/quality.yml` is prepared
to run on PRs, main pushes, and manual dispatch. It uses Java 11 and runs the standard
suite without secrets or optional native assets, then uploads test/style reports for
14 days, including on failure. Hosted execution still needs to occur after publication.
No workflow result or branch-protection setting is implied by this local validation.

## Review process to use for future changes

1. Identify a story/use case ID and the human lead from `specification.md`.
2. Describe final user-visible behavior, including errors, cancellations, and saved
   versus temporary data. Review shared contract changes with the relevant owner.
3. Run `clean verify`; attach actual counts and the style report. Run optional
   local-search tests when changing the model or vector adapter.
4. Update the README, specification, diagrams, and handoff when affected. Check a
   save/reopen/restart flow for persistence changes.
5. Ask a teammate other than the author to review behavior, dependency direction,
   migrations, test relevance, and documentation. Record the actual reviewer and
   response to feedback in the PR; do not tick this step in advance.
6. Merge only after the team's required checks/review are complete. If a check fails,
   fix it or explicitly explain a reviewed exception; do not claim a green build.

The [PR template](../.github/pull_request_template.md) prompts for these details.
This is a newly documented process, not a reconstruction of actions that never happened.

## Existing repository evidence and its limits

- [PR #19](https://github.com/ChuanBuJianRi/CSC207_final_project/pull/19)
  describes local bilingual retrieval, validation, and the shared data-access handoff.
- [PR #22](https://github.com/ChuanBuJianRi/CSC207_final_project/pull/22)
  describes Todo edit/delete/filter behavior, tests, and documentation changes.
- [PR #24](https://github.com/ChuanBuJianRi/CSC207_final_project/pull/24)
  merged the workspace redesign and reviewed creation flow into main.

The GitHub review endpoint returned **no submitted reviews** for these three PRs
when checked on 2026-11-28. They demonstrate PR use, not evidence of formal peer
approval or an observed review/fix cycle. Other informal discussions or other PRs
were not established by this check. Select a real future PR for the presentation
and preserve its actual reviewer feedback and resulting revision.

## Rubric evidence checklist

| Criterion | Evidence now provided | Still required from the team |
| --- | --- | --- |
| Specification | Confirmed leads, five user stories, MVP status, use-case flows and acceptance scenarios. | Match the exact lecture template if needed; finish or explicitly resolve the Calendar story. |
| Clean Architecture | Dependency overview, class and sequence diagrams, 5 dependency rules, settings refactor, disclosed debt. | Explain the diagrams and remaining exceptions during the presentation. |
| SOLID/design patterns | Concrete DIP/SRP/OCP/ISP discussion, Command-style handlers, Observer updates, extension example. | Confirm what is beyond starter/lecture code before making that rubric claim; rehearse the reasoning. |
| Code quality | Real Checkstyle reports, tests, failure probes, CI configuration, and PR template. | Run hosted CI after publication, address warnings incrementally, and obtain real teammate review. |

A prepared document or configured workflow is evidence of preparation, not a
guarantee of a rubric score. Slides, delivery, timing, demos, and answers remain
separate team work. No coverage percentage is claimed from a test count.

References: [Maven Checkstyle usage](https://maven.apache.org/plugins/maven-checkstyle-plugin/usage.html),
[severity/build options](https://maven.apache.org/plugins/maven-checkstyle-plugin/check-mojo.html),
[ArchUnit guide](https://www.archunit.org/userguide/html/000_Index.html),
[setup-java](https://github.com/actions/setup-java), and
[report artifacts](https://github.com/actions/upload-artifact).
