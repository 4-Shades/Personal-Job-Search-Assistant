# Embedding spike: results

- **Phase:** 3 (IMPLEMENTATION.md)
- **Date:** 2026-12-21
- **Questions:** SRS 4.3 "Should embeddings come from an in-process model or from Ollama?" and assumption A6 (match-strength thresholds)
- **Full report:** [2026-12-21-embedding-report.md](2026-12-21-embedding-report.md)
- **Test:** `EmbeddingSpikeTest` (`mvnw test -Pllm -Dtest=EmbeddingSpikeTest`)

## Sample

20 evidence items for a fictional candidate and 39 job requirements, each labeled Strong, Partial or Missing (24, 5 and 10), in `src/test/resources/evidence/retrieval-sample.json`. Synthetic, with labels drafted by the assistant. Each requirement is matched to its most similar evidence item by cosine similarity.

## Results

| Model | Runs | Load | Per item | Top-1 is relevant | Strong items in top 3 | Mean best similarity, Strong / Partial / Missing |
|---|---|---|---|---|---|---|
| all-MiniLM-L6-v2, quantized | in-process | 1.0 s | 2 ms | 26 of 29 | 28 of 28 | 0.50 / 0.32 / 0.30 |
| **bge-small-en-v1.5, quantized** | **in-process** | **0.6 s** | **2 ms** | **27 of 29** | **28 of 28** | **0.76 / 0.68 / 0.61** |
| embeddinggemma | Ollama | 3.0 s | 42 ms | 24 of 29 | 28 of 28 | 0.63 / 0.53 / 0.52 |

## Findings

1. **bge-small-en-v1.5 retrieves best and is about 20 times faster** than embeddinggemma through Ollama. It runs inside the application, so retrieval keeps working when Ollama is down, and no data leaves the process (SRS-86).
2. **Similarity separates present from missing well.** With bge-small, every Missing requirement scores 0.65 or below, and every Strong one 0.66 or above.
3. **Similarity cannot tell Partial from Strong.** Partial requirements score 0.63 to 0.74, overlapping both other groups. With only 5 Partial examples, this is weak evidence either way.
4. **Cost:** the in-process models need ONNX Runtime, a 75 MB library, which adds to the installer (SRS-90). bge-small-en-v1.5 and ONNX Runtime are MIT licensed.

## Proposed thresholds (A6)

For bge-small-en-v1.5, quantized, with the best-matching Verified evidence item:

| Match strength | Similarity |
|---|---|
| Strong | 0.75 or more |
| Partial | 0.66 to under 0.75 |
| Missing | under 0.66 |

These are deliberately cautious. On the sample they show no Missing requirement as matched and no Partial as Strong, at the cost of showing 9 of 24 Strong matches as Partial. The thresholds that score best on the sample (both at 0.68) label 33 of 39 correctly but show 3 requirements as better matched than they are. The SRS asks the application never to overstate the user's experience (SRS-38), so understating is the safer error.

Most understated matches are exact names, such as "React", "pandas" or "Linux", found word for word in the evidence. Phase 15 should add a deterministic rule: when a requirement's name appears in a Verified evidence item, the match is Strong. Recheck the thresholds then, and again with real evidence.
