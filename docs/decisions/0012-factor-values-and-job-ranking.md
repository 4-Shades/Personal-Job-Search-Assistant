# 0012: Factor values, ranking and corrections

- **Status:** Proposed (needs the product owner's review: the SRS names the factors but not how to calculate them)
- **Date:** 2026-12-29
- **Phase:** 16
- **Requirements:** SRS-1, SRS-24, SRS-26 to SRS-33, SRS-69, SRS-70, SRS-71, SRS-75; V2, V7

## How each factor gets its value

SRS 2.2.4 gives each factor a meaning. `FactorRules` turns it into a number from 0 to 1:

| Factor | Value | Excluded when |
|---|---|---|
| S Skills | Covered share of the skills. Strong covers fully, Partial half. A preferred item weighs half as much as a required one | The job lists no skills |
| T Technology | The same, for technologies. An item listed as both skill and technology counts here only | The job lists no technologies |
| E Experience | The average of the stated years (my years divided by the years asked, at most 1) and each qualification | The job states neither |
| P Projects | How similar the best Verified project is to the role (title, skills and technologies): 0 up to similarity 0.60, 1 from 0.75, a straight line between. 0 without a project | The job has no title, skills or technologies |
| C Career | The average of role, location and work arrangement, for those that both the job states and I target | Nothing can be compared, or I have set no targets |

Details:

- **Years** are the months covered by the employment in the profile. Overlapping jobs count once. All employment counts, whatever the field, because the profile does not say which field it was in.
- **Qualifications** are supported by education and certification evidence, and now also by the degrees and certifications in the profile (left open in decision 0011). An expired certification does not count. A degree in progress is at most Partial.
- **Role** is compared by words, not similarity: the model scores Frontend and Backend Developer 0.89. All words of a target in the title gives 1, some give 0.5.
- **Location:** "Manila" matches "Makati, Metro Manila". A remote job matches the target "Remote".
- **The limits for P** come from 9 synthetic roles and 7 synthetic projects. Projects for the role scored 0.72 to 0.82, projects for another field mostly 0.44 to 0.62, with one outlier of 0.68. `ProjectFitIT` checks a sample with the real model.

- **A missing requirement lowers the score once** (decided by the product owner, 2026-12-30). The model often reads "AWS Certified Developer" as a skill, as the technology "AWS" and as a qualification. Of missing items with the same name, one counts: the qualification before the technology before the skill. A missing item inside the name of a longer missing one ("AWS") is not counted either, unless the job description mentions it elsewhere too. The item that counts is required if any of its readings was. The explanation says what was not counted again. Items the candidate has are counted as before.

## Other decisions

| Topic | Decision |
|---|---|
| Scores are calculated, not stored | SRS 2.5 lists a match result among the data. Every score is instead calculated from the vault after unlocking and after each change to jobs, evidence, profile, targets or weights, so none can be out of date. Phase 18 must store the evidence links of each document itself |
| Scoring in the background (SRS-70, SRS-71) | Jobs are listed at once and "Scoring jobs..." is shown until the scores arrive. A result overtaken by a later change is dropped |
| "Missing required" (SRS-32) | Counts every required item without evidence, not only degrees and certifications. The details list them above the score |
| Filters (SRS-33) | The minimum is compared with the score as shown (59.96 is shown as 60.0 and passes 60). A job that does not state the location or deadline is left out when that filter is used |
| Weights (SRS-29) | Stored in the vault with the other settings; no migration needed |
| Corrections (SRS-24) | Requirements can be changed, added and removed. The years, work arrangement and deadline can be corrected too, because they count in E and C. A job that needed review becomes analyzed once corrected |
| Analyzing again | Replaces corrections, so the app asks first (left open in decision 0010) |

## Measured

`JobListPerfTest`, with a real vault, the real embedding model, 1,000 jobs of 8 requirements and 200 evidence items, on the development computer:

| | Time |
|---|---|
| Listing 1,000 jobs (SRS-75 allows 2 s) | 1.3 s |
| First scores after unlocking, in the background | 22 s |
| Rescoring without new texts | 0.3 s |

## Consequences

- The scores rank jobs; they are not a chance of being hired. Decision 0011 prefers understating, so scores tend to be low.
- A job that states little can score high on one factor. The details show which factors were excluded.
- A degree in other words ("Bachelor's degree in Computer Science" and "BS Computer Science") is at most Partial.
- The first scoring grows with the number of different requirement texts. Storing their vectors would shorten it, if 22 s proves too long.
- The limits for P rest on synthetic texts. Recheck them with real jobs (open item O1).
