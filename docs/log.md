# Daily log

One line per working day: done, next, blocked (IMPLEMENTATION.md section 2.2).

## Phase 1: Project skeleton

- 2026-12-21: Done: chose JDK 25, Maven, JUnit `@Nested` for scenarios, AssertJ (decision 0001). Installed Corretto 25. Created pom with test groups and profiles, Maven wrapper, `ui`/`app`/`domain`/`infra` packages, `JavaFxSmokeTest`, traceability report. Default build green in about 9 s, headless green, report shows 0 of 92. Next: phase 1 review and retrospective, then phase 2 (extraction spike). Blocked: nothing.

## Phase 2: Extraction spike

- 2026-12-21: Done: LangChain4j 1.24.1 and Hibernate Validator 9.2.0 added. `ExtractedJobRequirements` with validation, prompt v0, `RequirementExtractor`, 47 default tests green. Web variant's labeled set not found, so 20 synthetic labeled descriptions drafted as a stand-in. Spike measured: llama3.2:3b 86.6% recall (target 90%), about 3 s per job, but it invents degrees in 8 of 20 jobs. qwen2.5:3b 77.5%. Results in `docs/spikes/2026-12-21-extraction-spike.md`. Next: phase 3, starting with recommendations R1 to R5. Blocked: the real labeled set from the web variant.
