# 0008: Job intake and deduplication

- **Status:** Proposed (needs the product owner's review)
- **Date:** 2026-12-29
- **Phase:** 12
- **Requirements:** SRS-13, SRS-17, SRS-18, SRS-19, SRS-22, SRS-92 (deduplication); V3

## Decision

| Topic | Decision |
|---|---|
| Pasting | The user pastes the description and may type the URL, title, company, location and deadline (YYYY-MM-DD). Anything left empty is recorded as not stated (SRS-22). Title and company may now be not stated (migration V6 drops their NOT NULL). The source is "Manual" and the date found is the moment of saving, shown in the user's time zone. Requirement extraction stays in phase 14 |
| Normalizing | `ListingNormalizer` (domain) trims one-line fields, removes control characters and collapses whitespace. The description keeps its line breaks. A URL must be http or https with a host and at most 2000 characters. A bad URL, a bad deadline or an empty description is refused with a message, and nothing is saved |
| Duplicates (SRS-18) | Same source and source identifier, or the same URL compared as in A4. The listing is not saved, and the existing job is selected. The vault's unique constraints on `(source, source_job_id)` and `normalized_url` back the rule (V12) |
| Possible duplicates (SRS-19) | Same company, position and location compared as in A5. The job is saved and flagged against the earlier one. **All three must be stated:** a job with no location, for example, is never flagged, since an unknown value cannot match |
| Flags are computed | Flags are worked out from the stored jobs each time, not stored. Only the user's decisions are stored (migration V6): pairs marked "Not a duplicate", which are never flagged again, and the identities of merged jobs |
| Merge | Only a flagged pair can be merged, and only with a `UserEdit`, so no import or scheduled run merges on its own. The earlier job is kept. Values it does not state are taken from the later job, but its description and requirements are not. The later job is deleted. Its source identifier and URL are kept as a *merged identity*, so fetching that listing again counts as a duplicate of the kept job instead of creating it again |
| Jobs tab | Between Profile and Settings: "Paste a job..." opens a form, the table shows every SRS-17 field with "Not stated" where empty, and a flagged job shows "Not a duplicate" and "Merge". It all works by keyboard (`JobIntakeFlowTest`) |

## Consequences

- Phase 13 discovery calls the same `JobIntake.accept`, so fetched listings get the same rules.
- Jobs stored before this phase have no normalized URL. None could be created then, since there was no way to add jobs.
- When a job has several flags, the buttons act on the first one. The row says "and N more".
- A merged job is gone for good. Restoring it would need the backup in phase 26.
