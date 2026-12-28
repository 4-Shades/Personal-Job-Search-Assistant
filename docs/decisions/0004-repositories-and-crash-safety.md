# 0004: Repositories and crash safety

- **Status:** Accepted
- **Date:** 2026-12-27
- **Phase:** 7
- **Requirements:** SRS-89, groundwork for SRS-78

## Decision

| Topic | Decision |
|---|---|
| Data access | Plain JDBC, no ORM, matching the no-framework choice in decision 0002. Repositories implement ports in `app.port`: `EvidenceRepository`, `ProfileRepository`, `JobRepository` |
| Transactions | `Transactions.inTransaction(work)` runs one use case in one JDBC transaction, bound to the calling thread. A nested call joins the outer one. If a nested call fails, the whole transaction is rolled back, even when the outer work catches the failure. A repository used outside a transaction throws, so a forgotten transaction shows up in tests |
| Restoring stored items | `EvidenceItem.restore` and `CandidateProfile.restore` rebuild items with their saved status. `ArchitectureTest` allows only `jobassistant.infra.persistence` to call them; otherwise they would bypass the `UserEdit` rule from phase 5. Restored evidence still obeys the domain rules, and the schema checks repeat them |
| Durability | The H2 URL sets `WRITE_DELAY=0`. With H2's default delay, `CrashConsistencyIT` found that jobs reported as committed were missing after a forced kill (in one run, 11 of 11). Consistency always held. SRS-89 asks only for consistency, but later records must survive once confirmed, for example a submission before it is sent (SRS-65) |
| Job domain | `Job`, `JobRequirement`, `JobId`, `RequirementCategory` and `AnalysisState` were added to `domain.job` in this phase, because the job repository needs them. `WorkArrangement` moved there from `infra.llm`. The listing normalizer and deduplicator stay in phase 12. `normalized_url` stays empty until then |
| Profile order | `sort_order` is a field's place in the whole profile, so the order in which the user added fields is kept across employment, education and certification |

## Evidence

- `CrashConsistencyIT` kills a child JVM with `destroyForcibly()`, so no shutdown hook runs.
  - It kills once inside an uncommitted save, after waiting for H2's background writer.
  - It kills 5 times at random points in a loop of saves in the default build, and 50 times with `-Pslow`.
  - After each kill, every job must have all 40 of its requirements, and every job the child reported as committed must exist. All 50 kills passed after the `WRITE_DELAY=0` change.
- A document and its evidence links, the case named in the BDD scenario, arrive in phase 17. Its save must use the same transaction pattern.

## Consequences

- Each commit is written to the file at once. I did not measure the cost of writing every commit. Bulk work such as discovery (phase 13) should save one batch per transaction, not one per job.
- Writes reach the operating system at commit but are not forced to disk. A forced process kill loses nothing, but a power cut might lose the last commits.
- Repositories expect the caller to choose the transaction boundary. Use cases in later phases are responsible for that.
