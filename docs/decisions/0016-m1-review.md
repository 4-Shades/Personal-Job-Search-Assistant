# 0016: M1 review

- **Status:** Accepted by the product owner, 2026-12-30: M1 is signed off, with the open items below
- **Date:** 2026-12-30
- **Phase:** 20 (end of milestone M1)
- **Requirements:** SRS-70 to SRS-77, SRS-84, SRS-86 to SRS-88, SRS-91

## M1 exit criterion

"The user can go from a job description to a checked resume" (SRS 4.1). **Met on synthetic data.** `M1JourneyLlmTest` goes from a resume file and a pasted job to an exported resume and letter with the real model in 16 s. The job asked for a certification the candidate does not have; it is marked as missing and is in neither document.

Of the 92 requirements, 70 have a tagged test. The other 22 all belong to SRS phases 2 and 3.

## Verification

| V | Result | Evidence |
|---|---|---|
| V1 Claim traceability | Pass, synthetic | `ClaimTraceabilityLlmTest`: 1 of 161 proposals rejected, every claim in 10 resumes and 10 letters supported. `DocxExporterIT`. The reading of the 10 resumes was done in phase 18 (decision 0014) |
| V2 Missing qualification | Pass | `MissingQualificationAcceptanceTest`, with a scripted model that claims the certification in every draft |
| V3 Duplicate import | Pass | `DuplicateImportIT` |
| V5 Prompt injection | Pass | `PromptInjectionLlmTest`, `PlantedInstructionsTest` |
| V6 Source permission | Pass | `DiscoverJobsTest`, `DiscoveryFlowTest` |
| V7 Score accuracy | Pass | `MatchScorerTest` |
| V8 Local privacy | Automated part passes. **The capture with a network monitor is still to do** (R1) | `ExternalTrafficAcceptanceTest`, `NoListeningPortIT` |
| V10 Performance | Pass on the development computer. **Accuracy is known on synthetic descriptions only** (O1) | Table below |
| V11 Encryption | Pass | `H2VaultIT`, `PlaintextScanIT` |
| V14 Ollama unavailable | Pass | `CheckOllamaTest`, `AnalyzeJobTest`, `AppFlowTest` |

## Performance

Development computer, Windows 11, llama3.2:3b (digest `a80c4f17acd5`), one run each:

| Requirement | Limit | Measured |
|---|---|---|
| SRS-73 One extraction | 60 s | 4.4 s at most, after 13.6 s to load the model |
| SRS-74 Resume and letter | 5 minutes | 14.8 s |
| SRS-75 List 1,000 jobs | 2 s | 1.3 s |
| SRS-76 Required skills found | 90% | 91.4% on the 20 synthetic descriptions; 88.8% in phase 3, 91.4% in phase 14 |
| SRS-77 Usable after the passphrase, 1,000 jobs and 500 items | 10 s | 1.6 s |

## Security and privacy

- **Ports (SRS-84):** the production application, started and unlocked in a process of its own, listens on no TCP port and holds no UDP port. The headless run gets the same check when it exists (phase 22).
- **Traffic (SRS-86):** during the whole journey the process wrote to two addresses only: Ollama and the one permitted job source. The Java runtime reported the addresses, so traffic by a library would be seen too. An attempt that never connects, or a name lookup, would not be seen; that is one reason for the capture in R1.
- **Email and phone** are not in what Ollama receives.
- **Logs (SRS-87):** the application writes no log. Nothing it or its libraries print, and no file they write, shows the candidate's data, including after failures. An exported document is readable by design. Phase 21 adds run records, which must be added to this test.
- **Displayed content (SRS-88):** `HtmlSanitizerIT` (phase 14); no web view is used (ArchUnit).

## Keyboard (SRS-72)

`KeyboardReachFlowTest` finds every enabled control of the five main views with Tab alone, and Tab never gets stuck. The flow tests cover what the controls do.

## Open

| # | Item | Who and when |
|---|---|---|
| O1 | Rerun `ExtractionAccuracyLlmTest` with the 20 real labeled descriptions (`-Djobs.dir=...`) | Product owner provides them |
| R1 | V8: capture the traffic with a network monitor during one real run | Product owner, before real use |
| R2 | One missing certification was read as a skill, a technology and a qualification, so it lowers the score three times. Seen in the journey with the real model. A rule that counts such a requirement once is needed | **Closed 2026-12-30:** the product owner decided that it counts once (decision 0012) |
| R3 | SRS-91 was checked on Windows 11 only. Windows 10 is not tested | With the installer (phase 29, SRS-90) |
