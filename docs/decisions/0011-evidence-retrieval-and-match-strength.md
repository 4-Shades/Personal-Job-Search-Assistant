# 0011: Evidence retrieval and match strength

- **Status:** Proposed (needs the product owner's review: it changes the confirmed assumption A6)
- **Date:** 2026-12-29
- **Phase:** 15
- **Requirements:** SRS-11, SRS-27, SRS-31, SRS-32 (data), SRS-38, SRS-78, SRS-86; V2

## Decision

| Topic | Decision |
|---|---|
| Index | `InMemoryEvidenceIndex` holds one vector per evidence item, in memory only. A search compares with every item |
| Keeping it current (SRS-11) | `MatchEvidence` brings the index in line with the vault before **every** retrieval, instead of each use case updating it after a change. No change can be forgotten, and a rolled-back change cannot leave a wrong entry. Only new and changed texts are embedded |
| Start (SRS-78) | The index is rebuilt from the vault in the background after unlock. Imported items are stored as evidence, so the source files are not read again |
| Verified only (SRS-27) | Only Verified items decide the strength. Inferred items that would support a requirement are shown as "Unconfirmed", with a hint to confirm them |
| Shown (SRS-31) | In the Jobs tab, each requirement of the selected job has its strength and up to 3 evidence items with their source. A change in the knowledge base shows at once. Match details with scores come in phase 16 |
| Embedding model | bge-small-en-v1.5 in this process, as chosen in decision 0002. Now a compile dependency; the MiniLM test dependency is removed |

## Match strength: A6 changed

The confirmed rule (Strong from 0.75, Partial from 0.66) was set on sentence-length evidence. An imported skills list gives one-word items, and for those the model scores unrelated names high:

| Requirement | Best evidence | Similarity | Old rule |
|---|---|---|---|
| Golang | Python | 0.75 | Strong |
| Laravel | MySQL | 0.74 | Partial |
| Ruby on Rails | MySQL | 0.73 | Partial |
| AWS Certified Developer | Oracle Certified Associate, Java SE 8 Programmer | 0.67 | Partial |

Each overstates the candidate (SRS-38), and the last would hide a missing required qualification (V2). The rule now depends on the kind of requirement:

| Requirement | Strong | Partial |
|---|---|---|
| Any | The exact name is in the evidence. "Java" is not in "JavaScript". Names of one or two letters (Go, R, C) must match in case | |
| Skill | Similarity 0.75 or more | 0.66 or more (both as confirmed) |
| Technology | By name only | The name without the required version ("Java" for "Java 17"), or similarity 0.85 or more ("Postgres" for "PostgreSQL") |
| Qualification | By name, in education or certifications only | Similarity 0.70 or more, in education or certifications only |

Checked in the default build by `MatchStrengthIT`, with the real model:

- Labeled sample of phase 3: 30 of 39 correct, **0 overstated**, 9 understated. This closes open item O3 of decision 0002.
- 33 unrelated requirements against 17 mostly one-word items: all Missing.

## Telemetry in a library

The tokenizer library DJL, which the embedding model uses, probes a cloud metadata address when it loads and, on an Amazon computer, reports the instance to its makers. It can also download native files. `BgeEmbeddingModel` switches both off before loading. `BgeEmbeddingModelIT` checks in a separate process that no address is contacted, with a control showing that the plain library does try.

DJL unpacks its native library to `.djl.ai` in the user's home folder. It holds no user data, but an uninstaller should know about it (phase 32).

## Consequences

- **The rule prefers understating.** Related but different technologies (Kubernetes for Docker, TypeScript for React) are Missing, not Partial. "Technical writing" is Missing although the sample has API documentation.
- A name match does not read the sentence: "no experience with Docker" would count as Docker, and "React Native" as React. The evidence is shown beside the strength so the user can judge.
- Portfolios and licenses kept as project or skill evidence do not support a qualification.
- Degrees and certifications in the structured profile are not evidence items, so they do not support a qualification yet. Phase 16 must include them for factor E.
- The 0.70 and 0.85 limits rest on synthetic samples. Recheck them with real evidence.
