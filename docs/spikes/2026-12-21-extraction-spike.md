# Extraction spike: results

- **Phase:** 2 (IMPLEMENTATION.md). Feeds the M0 review in phase 3
- **Date:** 2026-12-21
- **Requirements measured:** SRS-76 (recall at least 90%), SRS-73 (within 60 s), SRS-21, SRS-22, SRS-23
- **Full reports:** [llama3.2:3b](2026-12-21-extraction-report-llama3.2_3b.md), [qwen2.5:3b](2026-12-21-extraction-report-qwen2.5_3b.md)

## Caveat first

The sample is **not** the web variant's 20 hand-labeled descriptions. Those were not found on this machine. These results come from 20 synthetic descriptions whose labels were drafted by the assistant (`src/test/resources/jobs/labeled/README.md`). Treat the numbers as a first reading. Rerun with the real set (`mvnw test -Pllm -Djobs.dir=...`) before the M0 decision.

## How recall is measured

A required skill or technology label counts as found when it appears in either of the extracted required lists, matched after normalization (`LabelMatcher`). Whether it landed under skills or technologies is reported separately as strict recall, because the match score keeps S and T apart. Confirm in phase 3 that this is the intended reading of SRS-76.

## Results

Prompt v0, temperature 0, seed 42. Each model run twice with identical results.

| Measure | llama3.2:3b | qwen2.5:3b | Target |
|---|---|---|---|
| **Required skill recall (SRS-76)** | **86.6%** (162 of 187) | 77.5% (145 of 187) | 90% |
| Strict recall (right list: skills vs technologies) | 69.0% | 48.7% | |
| Preferred recall | 81.4% | 86.0% | |
| Required qualification recall | 90.9% | 90.9% | |
| Minimum years correct | 20 of 20 | 10 of 20 | |
| Work arrangement correct | 20 of 20 | 20 of 20 | |
| Deadline correct | 19 of 20 | 19 of 20 | |
| Valid JSON on first attempt | 20 of 20 | 20 of 20 | |
| Time per extraction, mean / max | 2.7 s / 3.8 s | 3.1 s / 8.5 s | 60 s (SRS-73) |
| First call after Ollama start (model load) | 73 s | n/a | |
| Invented items (no basis in the text) | about 17 of 334 | 1 or 2 of 276 | 0 |

## Findings

1. **Recall is close to the target but below it.** llama3.2:3b reaches 86.6%. Most misses are capability phrases (for example "infrastructure as code", "requirements gathering", "stored procedures") rather than named technologies.
2. **llama3.2:3b invents requirements.** It added a Bachelor's or Master's degree to 8 of 20 jobs that ask for none, added Docker and Kubernetes to the data analyst job, and copied the prompt's own examples ("REST API design", "data modeling") into the technical writer job. This is the most serious finding: SRS-32 shows missing required qualifications prominently, so an invented degree would show the user a gap that does not exist, and could lower the score unfairly.
3. **Skills and technologies are often swapped.** Strict recall is 69%. In jd-20 every technology was listed as a skill. This affects factors S and T in the score.
4. **Structured output is reliable and fast.** Every response was valid JSON on the first attempt, and extraction takes about 3 s once the model is loaded, far inside the 60 s target. The first call after Ollama starts takes over a minute, so the interface must show progress then (SRS-70).
5. **qwen2.5:3b is not a better default.** It invents almost nothing, but its recall is 9 points lower and it gets years wrong half the time.
6. **Some misses are label wording.** For example "code reading" against the label "reading code". Review the labels before trusting small differences.

## Recommendations for phase 3

| # | Change | Expected effect |
|---|---|---|
| R1 | **Grounding check in code:** drop or flag any extracted item whose words do not appear in the description | Removes invented degrees and copied examples. Deterministic, so it can be unit tested. Supports SRS-25 and SRS-32 |
| R2 | **Prompt v1:** remove concrete example items, add few-shot examples that are clearly unrelated to the sample, state that degrees are listed only when written | Fewer copied examples and invented qualifications |
| R3 | **Deterministic fallback for dates and years:** parse deadlines and "N+ years" with regular expressions, and use the model only when that finds nothing | Fixes the missed deadline, independent of the model |
| R4 | **Technology dictionary:** move items found in a list of known technologies from skills to technologies | Raises strict recall without relying on the model |
| R5 | **Rerun on the real labeled set**, then decide. If recall is still under 90% after R1 to R4, plan on user correction (SRS-24) as the safety net rather than changing models | Decision based on the real sample |

## Phase 3 follow-up

R1, R3 and R4 were built as `ExtractionPostProcessor` (grounding check, text fields, technology dictionary), test first. R2 went through two versions. All runs on llama3.2:3b except the last row. Same synthetic sample.

| Prompt | Recall, model only | Recall after post-processing | Right list | Qualifications | Deadline | Arrangement | Items dropped |
|---|---|---|---|---|---|---|---|
| v0 | 86.6% | 86.6% | 81.3% | 90.9% | 20 of 20 | 20 of 20 | 17 |
| v1 ("do not assume a degree") | 87.2% | 87.2% | 82.4% | 72.7% | 20 of 20 | 19 of 20 | 3 |
| **v2 (v1 without the degree rule)** | **88.8%** | **88.8%** | **84.0%** | **90.9%** | **20 of 20** | **19 of 20** | **7** |
| v1, qwen2.5:3b | 82.9% | 82.9% | 67.9% | 45.5% | 20 of 20 | 20 of 20 | 0 |

Full reports: [v0](2026-12-21-extraction-report-llama3.2_3b-v0-postprocessed.md), [v1](2026-12-21-extraction-report-llama3.2_3b-v1-postprocessed.md), [v2](2026-12-21-extraction-report-llama3.2_3b-v2-postprocessed.md), [qwen v1](2026-12-21-extraction-report-qwen2.5_3b-v1-postprocessed.md).

- **The grounding check removed invented items without losing real ones.** On v0 it dropped 17 items, all invented (13 degrees, Docker and Kubernetes for a data analyst, and two copied prompt examples), and recall did not fall.
- **Text fields fixed every deadline,** including the one the model missed, and keep years at 20 of 20.
- **The dictionary raised "right list" from about 70% to 84%,** which matters for keeping factors S and T apart.
- **v1's "do not assume a degree" rule backfired:** the model stopped listing real requirements such as CCNA. With the grounding check in place, that rule is unnecessary, so v2 drops it.
- **v2 with post-processing is the best result, at 88.8%,** 1.2 points (about 2 items) short of the 90% target. The one arrangement miss is jd-04, which states no arrangement and was read as HYBRID.

## Reproduce

```
mvnw test -Pllm                                  # llama3.2:3b, the default
mvnw test -Pllm -Dollama.model=qwen2.5:3b        # another model
mvnw test -Pllm -Djobs.dir=path/to/real/sample   # the real labeled set
```

Reports and raw model output are written to `target/extraction-spike/`.
