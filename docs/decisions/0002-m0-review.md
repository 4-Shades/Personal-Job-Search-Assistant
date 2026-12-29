# 0002: M0 review

- **Status:** Accepted, with the open items below
- **Date:** 2026-12-21
- **Phase:** 3 (end of milestone M0)
- **Evidence:** [extraction spike](../spikes/2026-12-21-extraction-spike.md), [embedding spike](../spikes/2026-12-21-embedding-spike.md), `DocxSpikeTest`

## M0 exit criterion

SRS 4.1: "Extraction accuracy on the labeled sample is known." **Met on a synthetic sample**: 88.8% required recall with llama3.2:3b, prompt v2 and post-processing, against a target of 90% (SRS-76, a "should" requirement). The web variant's hand-labeled set is still missing, so the number must be confirmed on it (open item O1).

## Decision: go to M1

The spike shows that a 3B local model with deterministic checks is good enough to build on. The 1.2-point gap does not justify changing models: qwen2.5:3b was worse on every measure except inventing items, which the grounding check now handles. Per recommendation R5, user correction of extracted requirements (SRS-24, phase 16) is the safety net for what the model misses.

## Decisions

| Topic | Decision | Basis |
|---|---|---|
| LLM | **llama3.2:3b** (digest `a80c4f17acd5`), temperature 0, seed 42 | Extraction spike |
| Extraction prompt | **v2** (`prompts/extract-requirements-v2.txt`). v0 and v1 kept for comparison | Extraction spike, phase 3 follow-up |
| Post-processing | **Always applied:** grounding check (R1), deadline and years from the text (R3), technology dictionary (R4) | Removes invented items with no recall loss |
| Embeddings (SRS 4.3) | **In-process bge-small-en-v1.5, quantized** (`langchain4j-embeddings-bge-small-en-v15-q`). Moves to compile scope in phase 15. The MiniLM spike dependency is removed then | Best retrieval, about 20 times faster than Ollama, works without Ollama |
| Match strength (A6) | **Strong at 0.75 or more, Partial from 0.66, Missing under 0.66**, on the best Verified evidence item. Plus, in phase 15, an exact name match in Verified evidence is Strong | Cautious thresholds: no overstated match on the sample (SRS-38) |
| SRS-76 metric | A required label counts when it appears in either required list. The skills and technologies split is reported separately | Confirmed by the product owner, 2026-12-21 |
| Assumptions A1–A5, A7, A8, A12 | Confirmed as proposed in BDD.md section 14 | Confirmed by the product owner, 2026-12-21 |
| Dependency injection (SRS 4.3) | Plain Java with constructor injection. No Spring Boot. Revisit only if wiring becomes a burden | TDD.md section 3. Not contested |
| DOCX | Apache POI 6.0.0 writes and reads DOCX, including non-ASCII text | `DocxSpikeTest` |

## Open items

| # | Item | When |
|---|---|---|
| O1 | Rerun the extraction spike on the web variant's 20 hand-labeled descriptions (`-Djobs.dir=...`) and record the result here | As soon as the set is found. Before phase 14 at the latest |
| O2 | Review the synthetic labels in `src/test/resources/jobs/labeled/` and `evidence/retrieval-sample.json`, drafted by the assistant | Before relying on small differences |
| O3 | Recheck the match-strength thresholds with the exact-name rule and real evidence | Done in phase 15 on synthetic evidence: the rule now depends on the kind of requirement (decision 0011) |
| O4 | Work arrangement is still read by the model and was wrong once (a job that states none). Consider a text rule like R3 | Done in phase 14: a value with no wording for it in the text becomes not stated (decision 0010) |
| O5 | The first call after Ollama starts can take over a minute while the model loads. The interface must show progress (SRS-70) | Phase 8 and 14 |
| O6 | The technology dictionary was written while the sample was in view, so the "right list" gain may be optimistic. Check it on the real set | With O1 |
