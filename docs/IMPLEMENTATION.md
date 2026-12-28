# Personal Job Search Assistant (Java Desktop): Agile Implementation Guide

Document ID: JAVA-IMPL · Version 0.1 (draft) · Derived from JAVA-SRS 0.1, [BDD.md](BDD.md) and [TDD.md](TDD.md)

## 1. Purpose

This guide breaks the work into 32 short phases. Each phase delivers a working, tested increment that can be demonstrated. It tells you what to build in each phase, which requirements and scenarios it closes, and how to know it is done.

- **What to build** comes from JAVA-SRS.
- **How it should behave** comes from the scenarios in BDD.md.
- **Which tests to write first** comes from the slices in TDD.md.

### Naming

JAVA-SRS section 4.1 has four delivery phases, 0 to 3. To keep them apart from the 32 phases here, this guide calls them **milestones M0 to M3**.

| Milestone | SRS delivery phase | Phases in this guide | Done when (SRS 4.1) |
|---|---|---|---|
| M0 | 0: Spike | 1–3 | Extraction accuracy on the labeled sample is known |
| M1 | 1: Core | 4–20 | The user can go from a job description to a checked resume |
| M2 | 2: Automation and tracking | 21–29 | Jobs arrive on schedule and every application is tracked |
| M3 | 3: Advanced | 30–32 | The advanced features work without weakening the approval gate |

## 2. Working method

The project has one person who is developer, product owner and user (SRS 1.5). The usual agile practices are scaled down to fit.

### 2.1 Cadence

- **Phase length:** one week is suggested, so 32 phases take about 8 months. Choose a fixed length and keep it. If a phase's scope does not fit, move stories out of it rather than making it longer.
- **Buffer:** the last phase of each milestone (3, 20, 29, 32) includes hardening and review time. If you fall behind, use that time before moving the milestone date.

### 2.2 Practices per phase

| Practice | When | Output |
|---|---|---|
| Planning | Start of phase, 30 minutes | Selected stories, each a BDD scenario or TDD test list item. Confirm any assumption the phase depends on (section 5) |
| Daily log | Each working day, 5 minutes | One line in `docs/log.md`: done, next, blocked |
| Review and demo | End of phase | Run the demo listed for the phase on real or synthetic data. Record whether the exit criteria passed |
| Retrospective | End of phase, 15 minutes | One thing to keep and one to change, added to the log |
| Milestone review | End of phases 3, 20, 29, 32 | Run the milestone's acceptance tests (V1–V15) and decide go, adjust or stop |

### 2.3 Backlog

- **Stories** are BDD scenarios. A scenario's tags (`@SRS-n`, `@Vn`) are its acceptance criteria.
- **Technical tasks** are TDD test list items and the integration tests in TDD.md section 7.
- **Order:** follow the phases below. Within a phase, write the domain tests first, then use cases, infrastructure and UI.
- **Sizing:** use S, M or L. A phase should hold about one L or three M items. Split anything bigger.

### 2.4 Definition of ready

A story is ready when:

- [ ] its BDD scenario is written and tagged
- [ ] any assumption it depends on is confirmed (section 5)
- [ ] the ports it needs exist, or creating them is part of the story
- [ ] its test data exists, or creating it is part of the story

### 2.5 Definition of done

Use TDD.md section 12, plus:

- [ ] the phase's demo runs end to end
- [ ] the traceability report shows the phase's requirements as covered
- [ ] no resume content or personal details in logs, fixtures or commits (SRS-87)
- [ ] edits are reviewed and committed with a message that names the requirements

## 3. The 32 phases

Each phase lists its goal, the requirements it closes, the BDD sections and TDD slices it uses, the main tasks, and the exit criteria with a demo.

---

## Milestone M0: Spike (phases 1–3)

### Phase 1: Project skeleton

**Goal:** a project that builds, tests and opens a window.

- **Requirements:** groundwork for SRS-1 and SRS-92. Design constraints in SRS 2.6
- **TDD:** slice 0.3, section 2 (test levels and tags), section 4 (conventions)
- **Tasks**
  - Fix the LTS JDK and the build tool (Gradle or Maven, see TDD.md section 13)
  - Create the packages `ui`, `app`, `domain` and `infra`, and a `testFixtures` source set
  - Add JavaFX, JUnit 5 and TestFX with headless Monocle
  - Set up test groups `unit`, `usecase`, `integration`, `ui`, `llm`, `acceptance` and `slow`. The default build runs only the first four
  - Add the traceability report task: it lists SRS requirements that have no tagged test
  - Decide assumption A11 (how scenarios are run)
- **Exit criteria:** `JavaFxSmokeTest` passes headless. The default build runs in under a minute
- **Demo:** an empty window opens and closes. The traceability report lists all 92 requirements as uncovered

### Phase 2: Extraction spike

**Goal:** know how well Llama 3.2 3B extracts job requirements.

- **Requirements:** spike for SRS-2, 21, 76 (M0 exit criterion)
- **TDD:** slice 0.1, section 8, section 11 (labeled sample fixture)
- **Tasks**
  - Copy the 20 hand-labeled descriptions from the web variant into `src/test/resources/jobs/labeled/`
  - Draft the `JobRequirements` record with Jackson and Bean Validation annotations
  - Call Ollama through LangChain4j with structured output and prompt v0
  - Write `ExtractionSpikeTest` to report recall per description and overall
  - Measure time per extraction (SRS-73)
- **Exit criteria:** recall and time per extraction are measured and written down
- **Demo:** the recall report for all 20 descriptions

### Phase 3: DOCX spike and M0 review

**Goal:** prove the document pipeline and settle the open questions that block M1.

- **Requirements:** spike for SRS-42. Open questions in SRS 4.3
- **TDD:** slice 0.2
- **Tasks**
  - `DocxSpikeTest`: write a paragraph with POI and read it back
  - Try embeddings from Ollama and from an in-process model. Compare speed and retrieval quality on 20 evidence items
  - Propose the match-strength thresholds (assumption A6) from the labeled sample
  - Confirm assumptions A1–A5, A7, A8, A12 with yourself as product owner
  - Act on the phase 2 spike results ([docs/spikes/2026-12-21-extraction-spike.md](spikes/2026-12-21-extraction-spike.md)): grounding check (R1), prompt v1 (R2), and decide on R3 and R4. Rerun on the real labeled set if it has been found (R5)
  - Confirm the SRS-76 metric: a required label counts as found in either required list (skills or technologies)
  - **M0 review:** if recall is well below 90%, choose a direction before continuing: improve the prompt, try a different model, or plan more user correction (SRS-24)
- **Exit criteria:** M0 done when the extraction accuracy is known (SRS 4.1). Embedding source and A6 decided
- **Demo:** a DOCX created by the spike, plus a one-page decision record in `docs/decisions/`

---

## Milestone M1: Core (phases 4–20)

### Phase 4: Match scoring

**Goal:** the scoring formula, fully tested, with no UI.

- **Requirements:** SRS-26, 28, 29 (domain part), 69 (explanation data), 92 (scoring)
- **BDD:** section 7, the formula and weights scenarios
- **TDD:** slices 1.1 and 1.2. Test lists 6.1 and 6.2
- **Tasks**
  - `Factor`, `FactorValues`, `Weights`, `MatchScorer` and `MatchResult` in `domain.match`
  - Exclude unstated factors and rescale the rest. Handle "Not scorable" when nothing is stated
  - Explanation data: factor value, weight used and contribution
- **Exit criteria:** every item in test lists 6.1 and 6.2 checked. The V7 cases (75.5 and 69.375) pass
- **Demo:** run the tests and show the hand-calculated table matching

### Phase 5: Evidence domain

**Goal:** evidence items and the candidate profile as domain types.

- **Requirements:** SRS-8, 9, 10, 12 (domain part)
- **BDD:** section 4
- **TDD:** slice 1.3. Builders in `testFixtures`
- **Tasks**
  - `EvidenceItem` with type, text, source and status (Verified or Inferred)
  - `CandidateProfile` with structured fields that only a user action can change (SRS-12). Use a `UserEdit` token, the same pattern as the approval gate
  - Rules: imported items start Inferred, items entered by hand start Verified (A12), confirming keeps the source
  - Test data builders: `anEvidence()`, `aProfile()`
- **Exit criteria:** domain tests for status and structured-field protection pass
- **Demo:** tests showing that an import cannot change an employer and that confirming an item makes it Verified

### Phase 6: Encrypted vault

**Goal:** an encrypted H2 database that opens only with the passphrase.

- **Requirements:** SRS-58, 79, 80
- **BDD:** section 2 (passphrase, encryption and migration scenarios)
- **TDD:** slice 1.12. `H2VaultIT`, `PlaintextScanIT`, `MigrationIT`
- **Tasks**
  - Open H2 with AES file encryption and the passphrase. Refuse a wrong one without changing the file
  - Run Flyway migrations at unlock, copying the database file first
  - First schema: profile, evidence item, job, job requirement (SRS 2.5)
  - Keep all data files in the data folder chosen at setup
- **Exit criteria:** a wrong passphrase is refused. A byte scan of the data folder finds no known phrase (V11, partly). The migration backup can be opened
- **Demo:** create a vault, close it, inspect the file with a hex viewer, reopen it with the right and the wrong passphrase

### Phase 7: Repositories and crash safety

**Goal:** save and load domain objects with all-or-nothing writes.

- **Requirements:** SRS-89, groundwork for 78
- **TDD:** `CrashConsistencyIT`
- **Tasks**
  - Repositories for profile, evidence, jobs and requirements behind `app` ports
  - One transaction per use case, so a record and its links are saved together
  - Crash test: kill a child JVM in the middle of a save, then reopen
- **Exit criteria:** `CrashConsistencyIT` passes over many runs. Repository round-trip tests pass
- **Demo:** kill the process during a save and show that the reopened vault has no partial record

### Phase 8: Setup, unlock and Ollama health

**Goal:** the first-run experience.

- **Requirements:** SRS-2, 3, 57, 58, 59
- **BDD:** sections 2 and 3
- **TDD:** slice 1.15. `CheckOllamaTest`
- **Tasks**
  - `OllamaHealth` port and adapter: reachable, model listed, model missing
  - Setup wizard: Ollama check with setup steps, choice of data folder, passphrase with the cannot-be-recovered warning
  - Unlock screen
  - Settings for the Ollama address and model name
  - Show setup steps instead of failing when Ollama is down (V14)
- **Exit criteria:** V14 passes with Ollama stopped and with the model missing. Setup can be finished without Ollama
- **Demo:** fresh first run with Ollama stopped, then started
- **Note:** SRS-59 asks to offer a data export when the passphrase is created, but full export is SRS-81 in M2 (phase 28). In this phase, show the warning and offer to export later from settings. Confirm this reading (decision D1). Done: confirmed, decision 0005

### Phase 9: Knowledge base view

**Goal:** the user can manage evidence by hand.

- **Requirements:** SRS-1 (knowledge base view), 8, 9, 10
- **BDD:** section 4 (add, edit, confirm, delete scenarios)
- **TDD:** view model tests. TestFX wiring
- **Tasks**
  - List, filter, add, edit, delete and confirm evidence items
  - Show source and status on every item
  - Profile form for structured fields and target roles, locations and work arrangements (SRS-30 data)
- **Exit criteria:** every action works from the keyboard as well as the mouse (start of SRS-72)
- **Demo:** enter a profile and 10 evidence items by hand, confirm and delete some

### Phase 10: Document import

**Goal:** turn a resume or OJT report into Inferred evidence.

- **Requirements:** SRS-7, 10, 12
- **BDD:** section 4 (import scenarios)
- **TDD:** slice 1.13. `PdfResumeImporterIT`, `DocxReportImporterIT`
- **Tasks**
  - Extract text with PDFBox and POI. Reject other or damaged files cleanly
  - Split the text into candidate evidence items (rules first, LLM only if needed). Mark each Inferred with the file as source
  - Offer employers, titles and dates as suggestions the user accepts into the profile
  - Store the imported file inside the vault (SRS-79)
  - Synthetic fixtures with a known phrase for the plaintext scan
- **Exit criteria:** import tests pass. The plaintext scan still finds nothing after import
- **Demo:** import a synthetic resume and confirm three items

### Phase 11: GitHub import and credentials

**Goal:** evidence from selected repositories, with the token kept safe.

- **Requirements:** SRS-5, 85, 86 (partly)
- **BDD:** section 4 (GitHub scenario), section 12 (credentials scenario)
- **TDD:** `CredentialStorageIT`. `RecordingHttpGateway`
- **Tasks**
  - `HttpGateway` port with a recording double (reused in phase 13)
  - Store the GitHub token in the vault only
  - Let the user pick repositories. Read only those (README, languages, topics)
  - Turn each repository into Inferred project and skill items
- **Exit criteria:** no request for an unselected repository. The token is in no file outside the vault
- **Demo:** select two of three repositories and import

### Phase 12: Job intake and deduplication

**Goal:** add jobs by pasting, with no duplicates.

- **Requirements:** SRS-13, 17, 18, 19, 22, 92 (deduplication)
- **BDD:** section 5 (pasting, duplicate and possible-duplicate scenarios)
- **TDD:** slices 1.4 and 1.6. Test list 6.3
- **Tasks**
  - `ListingNormalizer` to the SRS-17 fields, with "Not stated" for missing values
  - `JobDeduplicator` with URL rules (A4) and company, position and location matching (A5)
  - Unique constraints on source identifier and normalized URL
  - Paste-a-job dialog. Possible-duplicate flag with "Not a duplicate" and "Merge"
- **Exit criteria:** every item in test list 6.3 checked. V3 passes
- **Demo:** paste the same job twice and a near-duplicate once

### Phase 13: Job sources and permitted discovery

**Goal:** fetch from permitted sources only, within their terms.

- **Requirements:** SRS-4, 14, 15, 16, 83
- **BDD:** section 5 (source, login, CAPTCHA and rate-limit scenarios)
- **TDD:** slice 1.5. Test list 6.8. `RssJobSourceIT`
- **Tasks**
  - Source list with a permitted flag and a minimum request interval
  - `JobSource` port. RSS adapter with Rome. Career page adapter with Jsoup for permitted pages
  - Stop on login redirects and CAPTCHAs. Honor `Retry-After` on status 429
  - A manual "Run discovery now" action. Scheduling comes in phase 21
- **Exit criteria:** V6 passes. A failing source does not stop the others
- **Demo:** run discovery against a fixture feed and a source not marked permitted

### Phase 14: Requirement extraction

**Goal:** analyze a job into typed requirements, safely.

- **Requirements:** SRS-21, 22, 23, 25, 88
- **BDD:** section 6
- **TDD:** slice 1.7. Test list 6.6. `HtmlSanitizerIT`
- **Tasks**
  - `AnalyzeJob` use case: up to 3 attempts (A3), then flag for manual review
  - Prompt with the description inside a delimited data block. No tool calling
  - Bean Validation on the extracted records
  - Sanitize fetched HTML before storing or showing it
  - Run the job's analysis in the background with progress (start of SRS-70, 71)
- **Exit criteria:** test list 6.6 checked. `PromptInjectionLlmTest` run and reported
- **Demo:** analyze a labeled description and a planted-instruction variant side by side

### Phase 15: Evidence index and retrieval

**Goal:** find the evidence behind each requirement.

- **Requirements:** SRS-11, 27, 31, 32 (data), 78
- **BDD:** section 4 (index scenarios), section 7 (evidence and match strength)
- **TDD:** slice 1.8. Test list 6.7
- **Tasks**
  - `EmbeddingModel` port with the source chosen in phase 3. `HashEmbeddingModel` for tests
  - `InMemoryEvidenceIndex`: add, replace, remove, Verified-only queries
  - Rebuild the index from the vault at unlock
  - Match strength Strong, Partial or Missing (A6)
- **Exit criteria:** test list 6.7 checked. A deleted item is never retrieved
- **Demo:** edit and delete evidence and watch retrieval change at once

### Phase 16: Matching end to end and job views

**Goal:** ranked, explained jobs in the interface.

- **Requirements:** SRS-1 (job list, match details, settings), 24, 26–33, 69, 70
- **BDD:** section 7, section 6 (correction scenario)
- **TDD:** slice 1.16. UI tests in TDD.md section 9
- **Tasks**
  - Compute the factor values from requirements, retrieved Verified evidence and the targets
  - Job list ranked by score, with score, location and deadline filters
  - "Missing required" marker in the list and at the top of the match details
  - Match details: each requirement with its evidence and match strength, and each factor with its value, weight and contribution
  - Weights form with a running total. Saving rescores every job
  - Editing extracted requirements triggers a rescore
- **Exit criteria:** V2 (match part) and V7 pass through the interface
- **Demo:** paste a job, analyze it, and explain its score from the match details

### Phase 17: Claim validation and approval gate

**Goal:** the two safety rules, fully tested in the domain.

- **Requirements:** SRS-36, 38, 39, 41 (domain part), 46, 47 (domain part), 92 (claim validation and approval gate)
- **TDD:** slices 1.9 and 1.11. Test lists 6.4 and 6.5
- **Tasks**
  - `Claim` and `ClaimValidator`: Verified links only, plus checks on years, employers, certifications, titles and dates
  - Revalidate only changed claims
  - `ApprovalGate` bound to a content hash, with a `UserApproval` token only the UI can create
- **Exit criteria:** every item in test lists 6.4 and 6.5 checked. All four SRS-92 modules now have their full tests
- **Demo:** tests showing a flagged inflated claim, and an approval voided by one changed field
- **Note:** approval is an M2 feature, but SRS-92 requires its tests in M1, so the domain part is built here (TDD.md slice 1.11)

### Phase 18: Resume and cover letter generation

**Goal:** documents drafted from Verified evidence only.

- **Requirements:** SRS-34, 35, 37, 44
- **BDD:** section 8 (generation, structured facts and version scenarios)
- **TDD:** slice 1.10. `ResumeAssemblerTest`
- **Tasks**
  - Select and order Verified evidence for the job. The LLM rephrases bullet text only
  - Copy employers, titles, dates, education and certifications straight from the profile
  - Cover letter from Verified evidence and the job description
  - Link each claim to its evidence and run `ClaimValidator` on the draft
  - Save documents as versions with their job and evidence links. Approved versions are never overwritten
- **Exit criteria:** generated drafts pass validation or show their flagged claims. Timing for SRS-74 measured
- **Demo:** generate a resume and cover letter for the phase 16 job

### Phase 19: Document review and DOCX export

**Goal:** check, edit and export a resume. This completes the M1 user journey.

- **Requirements:** SRS-1 (document review view), 39, 40, 41, 42
- **BDD:** section 8 (review, edit and export scenarios)
- **TDD:** slice 1.14. `DocxExporterIT`
- **Tasks**
  - Review screen with each claim beside its evidence, editable
  - Recheck changed claims on edit. Disable export while any claim is flagged
  - `DocumentExporter` port and `DocxExporter`
- **Exit criteria:** export is blocked by a flagged claim and allowed once it is removed or supported. The exported DOCX matches the review screen
- **Demo:** the full M1 journey: job description in, checked resume out

### Phase 20: M1 hardening and review

**Goal:** meet the security, privacy, usability and performance requirements, then sign off M1.

- **Requirements:** SRS-70–77, 84, 86, 87, 88, 91
- **BDD:** section 12 (security and privacy), performance scenarios in sections 2, 6, 7 and 8
- **TDD:** slice 1.17. `NoListeningPortIT`, `LogRedactionIT`. Section 8 (LLM tests). `slow` UI tests
- **Tasks**
  - Check that no listening port is opened, logs are redacted, and only the Ollama address receives candidate data
  - Keyboard pass over every main view (SRS-72)
  - Performance runs with 1,000 jobs and 500 items (SRS-75, 77). Profile and fix
  - Full LLM test run with the model digest recorded
  - Run on Windows 10 or later (SRS-91). macOS and Linux only if decided (open question in SRS 4.3)
  - **M1 review:** run V1, V2, V3, V5, V6, V7, V8, V10, V11 and V14
- **Exit criteria:** M1 is done when the user can go from a job description to a checked resume (SRS 4.1), and the listed V-tests pass or have a recorded plan
- **Demo:** M1 acceptance run and the traceability report for all SRS phase 1 requirements

---

## Milestone M2: Automation and tracking (phases 21–29)

### Phase 21: Scheduler and workflow runs

**Goal:** discovery and analysis run on a schedule, and failures are recorded.

- **Requirements:** SRS-20, 60, 64, 65
- **BDD:** section 5 (schedule scenarios), section 11 (run failure and retry scenarios)
- **TDD:** slices 2.1 and 2.3. Test list 6.9
- **Tasks**
  - Workflow run entity: workflow, state, time, error (SRS 2.5)
  - Built-in scheduler on an injected `Clock`. One catch-up run after missed intervals (A7)
  - Run workflows A to D from the interface and from the scheduler
  - Retries that skip work already stored
- **Exit criteria:** a failed run is recorded and reported. Retrying stores no duplicates
- **Demo:** schedule discovery every few minutes and break a source on purpose

### Phase 22: Single writer and headless run

**Goal:** a headless run that never conflicts with the open interface.

- **Requirements:** SRS-62, 63, 65
- **BDD:** section 11 (headless and concurrency scenarios)
- **TDD:** slice 2.2. `VaultLockIT`, `HeadlessRunnerTest`
- **Tasks**
  - `VaultLock` with an exclusive lock file (A9)
  - Headless command-line flag: run due tasks, start no JavaFX, exit with code 0
  - Skip and leave a notice when the vault is already locked. The interface shows the notice
  - Decide whether the headless run is needed besides tray mode (open question in SRS 4.3)
- **Exit criteria:** V12 passes
- **Demo:** start a headless run while the interface is open

### Phase 23: Tray, start at login and notifications

**Goal:** the application keeps working in the background and tells the user.

- **Requirements:** SRS-6, 61
- **BDD:** section 10 (tray and email scenarios), section 11 (tray scenarios)
- **TDD:** slice 2.7
- **Tasks**
  - Tray icon. Closing the window keeps the scheduler running
  - Start at login on Windows
  - `Notifier` port with a tray adapter, and an optional email adapter with credentials in the vault (SRS-85)
- **Exit criteria:** run failure notifications arrive through the tray. No email is sent while it is disabled
- **Demo:** close the window, let a run fail, see the tray notification

### Phase 24: Application packages and submission

**Goal:** prepare, approve and record applications.

- **Requirements:** SRS-1 (application tracker view begins), 45, 46, 47, 48, 50, 51
- **BDD:** section 9
- **TDD:** slice 2.4. `SubmitApplicationTest`
- **Tasks**
  - Application entity and package: resume version, cover letter version, field values
  - Connect the phase 17 `ApprovalGate` to an approval action in the UI
  - Warn before approving when the same company and position were applied for already
  - Manual submission: open the page in the browser, then mark Applied
  - Record status, time and document versions
- **Exit criteria:** V4 passes through the interface. No code path except the UI can approve
- **Demo:** prepare, approve, edit (approval voided), approve again, apply manually

### Phase 25: Tracking and dashboard

**Goal:** see where every application stands.

- **Requirements:** SRS-1 (application tracker view), 52, 53
- **BDD:** section 10 (status and dashboard scenarios)
- **TDD:** slice 2.5
- **Tasks**
  - Statuses Saved to Withdrawn with a dated history (A8)
  - Dashboard by status, with upcoming deadlines and follow-ups
- **Exit criteria:** every status can be set and its history shown
- **Demo:** move an application through several statuses

### Phase 26: Reminders and interview notes

**Goal:** follow-ups that are never missed, even when the application was closed.

- **Requirements:** SRS-54, 55, 56
- **BDD:** section 10 (reminder and interview scenarios)
- **TDD:** slice 2.6. Test list 6.10
- **Tasks**
  - Follow-up reminder after a configurable period, 7 days by default
  - At start, show reminders that fell due while closed
  - Interview feedback, notes and outcomes per application
- **Exit criteria:** V13 passes
- **Demo:** set the clock past a reminder while closed, then start the application

### Phase 27: PDF export

**Goal:** export documents to PDF as well as DOCX.

- **Requirements:** SRS-43
- **BDD:** section 8 (PDF scenario)
- **TDD:** slice 2.8. `PdfExporterIT`
- **Tasks**
  - `PdfExporter` with OpenPDF, behind the same `DocumentExporter` port and the same validation block
- **Exit criteria:** PDF text extracted with PDFBox equals the DOCX text
- **Demo:** export one resume to both formats
- **Note:** this phase is light. Use the spare time for M2 bug fixes or for decisions D2 and D3

### Phase 28: Export, delete, backup and restore

**Goal:** the user owns their data completely.

- **Requirements:** SRS-59 (full export offer), 81, 82
- **BDD:** section 12 (data scenarios)
- **TDD:** slice 2.9. `DeleteAllDataIT`, `BackupRestoreIT`
- **Tasks**
  - Export all data to a file the user chooses
  - Permanent delete of the database, index and generated files, with confirmation
  - Backup and restore to a chosen file
  - Connect the passphrase warning from phase 8 to the real export
- **Exit criteria:** V9 passes
- **Demo:** back up, delete everything, restore

### Phase 29: Installer and M2 review

**Goal:** an installer that works on a clean machine, then sign off M2.

- **Requirements:** SRS-90, 91
- **BDD:** section 12 (clean install scenario)
- **TDD:** slice 2.10
- **Tasks**
  - Build a Windows installer with jpackage that includes a Java runtime
  - Install on a machine or virtual machine with no JDK and complete first run (V15)
  - **M2 review:** run V4, V9, V12, V13 and V15, and rerun the M1 V-tests
- **Exit criteria:** M2 is done when jobs arrive on schedule and every application is tracked (SRS 4.1)
- **Demo:** clean install, first run, a scheduled discovery, one tracked application

---

## Milestone M3: Advanced (phases 30–32)

### Phase 30: Portal submission

**Goal:** submit through portals that allow it, through the same approval gate.

- **Requirements:** SRS-49, 46, 47
- **BDD:** section 9 (automated submission scenario)
- **TDD:** slice 3.1
- **Tasks**
  - Check each candidate portal's terms first (SRS-83). Build only integrations that permit submission
  - `SubmissionChannel` adapter for each. Every path goes through `ApprovalGate`
  - A submission with an unknown outcome is never retried automatically (A10)
- **Exit criteria:** V4 still passes with the new channel
- **Demo:** submit an approved package to a permitting portal, or to a test endpoint if none permits it

### Phase 31: Interview preparation

**Goal:** likely questions, each backed by evidence or marked as a gap.

- **Requirements:** SRS-66
- **BDD:** section 13
- **TDD:** slice 3.2
- **Tasks**
  - Generate likely questions from the job's requirements
  - Link each to Verified evidence or mark it as a gap
- **Exit criteria:** every suggested question has evidence or a gap marker
- **Demo:** interview preparation for an analyzed job

### Phase 32: Outcome analysis and final review

**Goal:** honest outcome reporting, then sign off the whole project.

- **Requirements:** SRS-67, 68
- **BDD:** section 13
- **TDD:** slice 3.3
- **Tasks**
  - Report invitations and rejections by resume variant and skill combination, with sample sizes
  - Describe patterns as correlations. Recommend no variant below 20 applications each
  - **Final review:** run V1–V15 and the traceability report. Update JAVA-SRS to version 1.0 with confirmed assumptions and answered open questions
- **Exit criteria:** M3 is done when the advanced features work without weakening the approval gate (SRS 4.1)
- **Demo:** outcome report with a variant below the minimum, and the final acceptance run

---

## 4. Requirement coverage by phase

| Requirements | Phase |
|---|---|
| 1 | 9, 16, 19, 24, 25 |
| 2, 3, 57 | 8 |
| 4, 14, 15, 16, 83 | 13 |
| 5 | 11 |
| 6, 61 | 23 |
| 7 | 10 |
| 8, 9, 10 | 5, 9, 10 |
| 11, 78 | 15 |
| 12 | 5, 10 |
| 13, 17, 18, 19 | 12 |
| 20, 60, 64 | 21 |
| 21, 22, 23, 25 | 14 |
| 24, 26–33, 69 | 16 (26, 28, 29 start in 4) |
| 34, 35, 37, 44 | 18 |
| 36, 38 | 17 |
| 39, 40, 41, 42 | 17, 19 |
| 43 | 27 |
| 45, 48, 50, 51 | 24 |
| 46, 47 | 17, 24, 30 |
| 49 | 30 |
| 52, 53 | 25 |
| 54, 55, 56 | 26 |
| 58, 79, 80 | 6 |
| 59 | 8, 28 |
| 62, 63 | 22 |
| 65 | 21, 22 |
| 66 | 31 |
| 67, 68 | 32 |
| 70, 71 | 14, 16, 20 |
| 72–77 | 20 (73 and 76 measured in 2) |
| 81, 82 | 28 |
| 84, 86, 87 | 20 (86 starts in 11) |
| 85 | 11 |
| 88 | 14 |
| 89 | 7 |
| 90 | 29 |
| 91 | 20, 29 |
| 92 | 4, 12, 17 |

| Verification test | Passes first in phase |
|---|---|
| V3 | 12 |
| V6 | 13 |
| V7 | 4 (domain), 16 (interface) |
| V2, V5 | 16, 18 (V5 reported in 14) |
| V1 | 19 |
| V14 | 8 |
| V11 | 6 (scan), 8 (refusal through the interface) |
| V8, V10 | 20 |
| V12 | 22 |
| V4 | 17 (domain), 24 (interface), 30 (portal) |
| V13 | 26 |
| V9 | 28 |
| V15 | 29 |

## 5. Assumptions and decisions schedule

Confirm each one at or before the planning of the phase that first depends on it.

| Item | Source | Confirm by phase |
|---|---|---|
| A11 Scenario runner | BDD.md section 14 | 1 (done: JUnit `@Nested`, decision 0001) |
| Build tool and LTS JDK | TDD.md section 13, SRS 2.6 | 1 (done: Maven, JDK 25, decision 0001) |
| A1 Rounding, A2 Weight tolerance | BDD.md section 14 | 3 (done: as proposed, decision 0002) |
| A3 Retry count | BDD.md section 14 | 3 (done: as proposed, decision 0002) |
| A4 URL equality, A5 Possible duplicates | BDD.md section 14 | 3 (done: as proposed, decision 0002) |
| A6 Match-strength thresholds | BDD.md section 14 | 3 (done: 0.75 and 0.66, decision 0002; recheck in 15) |
| A12 Manually added evidence is Verified | BDD.md section 14 | 3 (done: as proposed, decision 0002) |
| Embeddings: Ollama or in-process | SRS 4.3 | 3 (done: in-process bge-small-en-v1.5, decision 0002) |
| Spring Boot or plain Java | SRS 4.3 | 3 (done: plain Java, decision 0002) |
| Is Llama 3.2 3B good enough | SRS 4.3 | 3 (done: yes with prompt v2 and post-processing, decision 0002), revisited in 20 |
| D1 Reading of SRS-59 export offer | Phase 8 note | 8 (done: warn and point to Settings, decision 0005) |
| Which operating systems | SRS 4.3 | 20 |
| Target hardware | SRS 4.3 | 20 (performance runs) |
| A7 Scheduler catch-up | BDD.md section 14 | 21 |
| A9 Single-writer lock, and whether headless is needed | BDD.md section 14, SRS 4.3 | 22 |
| A8 Status transitions | BDD.md section 14 | 25 |
| D2 Coverage tool and target | TDD.md section 12 | 27 at the latest |
| D3 AssertJ or plain JUnit assertions | TDD.md section 6.1 | 1 (done: AssertJ, decision 0001) |
| A10 Submission retry | BDD.md section 14 | 30 |

## 6. Risks

| Risk | Signal | Response | Phase |
|---|---|---|---|
| The 3B model extracts too poorly | Recall well under 90% in phase 2 | Improve the prompt, try another local model, lean on user correction (SRS-24) | 3 |
| Generation exceeds 5 minutes | Timing in phase 18 | Generate sections separately, cache retrieval, shorten prompts | 18, 20 |
| Claim checking is unreliable | Many false flags in phase 18 | Keep the final decision in deterministic code. Use the LLM only to suggest evidence links | 17, 18 |
| Few job sources permit automated access | Source review in phase 13 | Rely on pasting jobs (SRS-13), which is enough for M1 | 13 |
| H2 encryption slows the 1,000-job load | Phase 20 performance run | Index columns, page the list, load details on demand | 20 |
| Scope grows during a phase | Stories carried over twice | Move them to the backlog and keep the phase length fixed | Any |
| Personal data leaks into the repository | Review before each commit | Synthetic fixtures only (TDD.md section 11), log redaction test | All |
