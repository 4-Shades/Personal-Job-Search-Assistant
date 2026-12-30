# 0017: Scheduler and workflow runs

- **Status:** Proposed (needs the product owner's review, above all when documents are written without being asked for)
- **Date:** 2026-12-30
- **Phase:** 21
- **Requirements:** SRS-20, SRS-60, SRS-64, SRS-65; assumption A7

## Decisions

| Topic | Decision |
|---|---|
| Schedules | One per workflow: job discovery, job analysis, resumes and cover letters. All are **off** until the user switches them on, because discovery contacts other sites. The interval is 5 minutes to 7 days, 6 hours at first |
| When a run is due | One interval after the last recorded start of that workflow, whoever started it. Runs for a single job do not count. A schedule that never ran is due at once |
| Missed runs (A7) | One run when the vault is next unlocked, then a full interval until the next |
| After a failure | The next scheduled run comes one interval later. There is no automatic retry in between, so a source with trouble is not asked again and again |
| Order | Discovery, then analysis, then documents, one after the other, so that a new job can go through all three in one check. Due runs are looked for every 30 seconds |
| Documents on a schedule | Only for jobs that score 70 or more, are still open and have no documents yet; at most 3 jobs per run, best first. The user starts everything else |
| Applications (workflow D) | Not on a schedule. Submitting always needs the user's approval (SRS-46). Its packages come with the application phases, and a failed submission is already never sent again by itself (decision 0013) |
| What is recorded | Workflow, who started it, the job if it was for one, state, start, end, and the result or error (migration V9). This includes what the user starts in the Jobs and Documents tabs |
| Discovery with one failing source | The run is Failed, and names the source. The jobs of the other sources are stored |
| Retry (SRS-65) | Does the work again but skips what is stored: known jobs, analyzed jobs, jobs with documents newer than the failed run. It never replaces requirements, which may hold corrections |
| Run cut off by a crash or by locking the vault | Marked as failed at the next unlock, and reported |
| Reporting (SRS-64) | A notice above the tabs until it is dismissed. The `Notifier` port takes the tray and email in phase 23 |
| The model | Does one job at a time. What the user starts waits for the job going on, not for the whole scheduled run |

## A fault found and corrected

After the vault was locked, work still running in the background could open the database again, because the data source kept the key. This was possible since phase 6 and became likely with scheduled runs. `LockableDataSource` now refuses every connection once the vault is locked (`VaultLockedIT`).

## Consequences

- Nothing runs while the application is closed or the vault locked. Phase 22 adds runs from the Windows Task Scheduler.
- The run log is not shortened. The Automation tab shows the latest 200 runs.
- The limits of 70 points and 3 jobs are first guesses; they are constants in `Workflows`.
