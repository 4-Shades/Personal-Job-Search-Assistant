# 0013: Claim validation and approval gate

- **Status:** Proposed (needs the product owner's review)
- **Date:** 2026-12-29
- **Phase:** 17
- **Requirements:** SRS-36 to SRS-39, SRS-41, SRS-46, SRS-47, SRS-51, SRS-65, SRS-92; V2, V4

Domain rules and use case only. Phases 18 and 19 connect the claims to generation, review and export; phase 24 connects the approval to the interface and storage.

## Claim validation

A Verified link is not enough: a claim linked to "Built a REST API" could be edited to "Led a team of 12 engineers". So `ClaimValidator` also compares the claim's text with the linked evidence and the profile. It uses fixed rules and no language model.

| Checked | Supported by |
|---|---|
| Links | Every linked item exists and is Verified. One unconfirmed or deleted item flags the claim |
| Years of experience | A linked item that states at least as much about the same subject, or the months of employment in the profile. For years in a field ("3 years of Java"), only jobs whose title or employer names the field count |
| Certifications | A valid one in the profile, or a certification in the linked evidence |
| Degrees | The same level, completed, in the profile or linked evidence. A degree in progress supports "pursuing" only |
| Employers, titles, dates | The profile or the linked evidence. If the claim names an employer, the title and dates must be of that job |
| Numbers | The same number in the linked evidence. 1,200, 1.2k and "forty percent" are understood |
| Names | Capitalized names and known technologies must be in the linked evidence or the profile |
| Words that raise a claim | Leading, managing, awards, results, proficient or skilled, expert, senior, large scale: a word of the same group must be in the linked evidence |
| Wording | At least half of the claim's other words are in the linked evidence, in any form |

When in doubt a claim is flagged, because the user can fix a flag but not take back a false statement already sent.

**Checking again (SRS-41).** A claim is checked again when its text, its links, its evidence or the profile changed, and not otherwise. Export checks against the facts of that moment, so evidence deleted after the review still blocks it.

**Structured fields (SRS-37)** are kept apart from claims. A field that differs from the profile is refused.

### Measured on synthetic rewrites

| | Honest rewrites passed | Inflated rewrites flagged |
|---|---|---|
| First batch, before the rules were adjusted | 14 of 15 | 20 of 24 |
| Second batch, written after adjusting | 15 of 15 | 19 of 20 |

After the last adjustment all 30 honest rewrites pass and 42 of 44 inflated ones are flagged (`ClaimSamplesTest`). The samples were written by the same hand as the rules, so phase 18 must measure real model output.

**Changed 2026-12-30 by the product owner:** "proficient" and "skilled" are flagged unless the linked evidence uses one of them, because evidence that names a skill does not say how good the candidate is at it. They had counted as honest. "Proficient" in the evidence does not support "expert". The samples now hold 30 honest rewrites, which all pass, and 50 inflated ones, of which 48 are flagged.

### Known limits

- Numbers in another order are not noticed: "from 75% to 40%".
- One added ordinary word is not noticed: "secured confidential databases".
- A number is not tied to what it counts: "12 reports" supports "12 engineers" if the other words fit.
- The rules read English only.

The user sees each claim beside its evidence before exporting (SRS-40), which is the second check.

## Approval gate

| Topic | Decision |
|---|---|
| What an approval covers | A SHA-256 over the package id, job, destination address, document versions and bytes, and field values. Each part is written with its length, so text cannot move between fields unnoticed |
| Changing and changing back | Needs approval again: a revision number is part of the hash |
| Who can approve | `UserApproval` can only be created in `jobassistant.ui` and never kept in a field. `ArchitectureTest` checks both, and that only `SubmitApplication` calls a `SubmissionChannel` |
| Refused requests | Recorded as refused; nothing is sent |
| Sending twice (SRS-65, A10) | The start is recorded before sending. A package that was sent, or may have been after an error or crash, is not sent again. Only a certain "not sent" can be retried |
| Applying twice (SRS-51) | `EarlierApplication.sameAs` finds earlier applications for the same company and position, whatever the location |

## Left for later phases

- **Phase 18:** pass the known technologies and the job's required items as watched names. A certification or degree in the profile is not an evidence item, so a claim about one still needs a linked item.
- **Phase 24:** store approvals, revisions and attempts in the vault; show the warning about an earlier application before approving; let the user settle an unknown outcome.
