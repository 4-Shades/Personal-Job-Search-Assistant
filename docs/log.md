# Daily log

One line per working day: done, next, blocked (IMPLEMENTATION.md section 2.2).

## Phase 1: Project skeleton

- 2026-12-21: Done: chose JDK 25, Maven, JUnit `@Nested` for scenarios, AssertJ (decision 0001). Installed Corretto 25. Created pom with test groups and profiles, Maven wrapper, `ui`/`app`/`domain`/`infra` packages, `JavaFxSmokeTest`, traceability report. Default build green in about 9 s, headless green, report shows 0 of 92. Next: phase 1 review and retrospective, then phase 2 (extraction spike). Blocked: nothing.

## Phase 2: Extraction spike

- 2026-12-21: Done: LangChain4j 1.24.1 and Hibernate Validator 9.2.0 added. `ExtractedJobRequirements` with validation, prompt v0, `RequirementExtractor`, 47 default tests green. Web variant's labeled set not found, so 20 synthetic labeled descriptions drafted as a stand-in. Spike measured: llama3.2:3b 86.6% recall (target 90%), about 3 s per job, but it invents degrees in 8 of 20 jobs. qwen2.5:3b 77.5%. Results in `docs/spikes/2026-12-21-extraction-spike.md`. Next: phase 3, starting with recommendations R1 to R5. Blocked: the real labeled set from the web variant.

## Phase 3: DOCX spike and M0 review

- 2026-12-21: Done: the product owner confirmed assumptions A1 to A5, A7, A8 and A12 and the SRS-76 metric. Built `ExtractionPostProcessor` test first (grounding check, deadline and years from the text, technology dictionary) and prompt v2: llama3.2:3b now reaches 88.8% recall and 20 of 20 deadlines and years, with no invented degrees. DOCX round trip with POI passes. Embedding spike: in-process bge-small-en-v1.5 is best (27 of 29 top-1, 2 ms per item); A6 thresholds set to 0.75 and 0.66. M0 review: go to M1 with conditions (decision 0002). Next: phase 4. Blocked: the real labeled set (open item O1).

## Phase 4: Match scoring

- 2026-12-23: Done: `Factor`, `FactorValues`, `Weights`, `MatchScorer`, `MatchResult`, `FactorContribution` and `ScoreRounding` in `domain.match`, test first (38 tests, red then green). V7 cases 75.5 and 69.375 pass exactly. Decimal arithmetic is used because doubles give 69.37499999999999. Weights with weight 0 on every stated factor are "Not scorable". Three test list 6.1 items and the rescoring use case moved to phase 16, where factor values come from evidence. Next: phase 4 review, then phase 5 (evidence domain). Blocked: nothing.

## Phase 5: Evidence domain

- 2026-12-25: Done: `EvidenceItem`, `EvidenceSource`, `EvidenceType`, `EvidenceStatus`, `EvidenceId` in `domain.evidence`; `CandidateProfile`, `Employment`, `Education`, `Certification`, `ProfileSuggestion` in `domain.profile`; `UserEdit` token in `domain`. Test first (44 new tests, red then green). Added ArchUnit 1.5.1 (test scope): only `ui` may create a `UserEdit`, none may be stored, the domain depends only on the JDK, and each rule is shown to catch a breaking class. Builders `anEvidence()` and `aProfile()` in `testfixtures`. Deleting evidence stays with storage (phase 7). Next: phase 5 review, then phase 6 (encrypted vault). Blocked: nothing.

## Phase 6: Encrypted vault

- 2026-12-25: Done: H2 2.6.260 and Flyway 13.15.0 added. Found that H2 derives its AES key with only 10 PBKDF2 iterations, so the passphrase is stretched first (PBKDF2-HMAC-SHA256, 600,000 iterations, about 0.5 s) and checked against a verifier in `vault.properties` before H2 opens the file (decision 0003). `H2Vault` create and open, first schema V1, backup before migration, restore on a failed migration, H2 trace file off. Surefire now runs `*IT` classes. 29 new tests, red then green, with controls for the plaintext scan and the failed migration. Next: phase 6 review, then phase 7 (repositories and crash safety). Blocked: nothing.

## Phase 7: Repositories and crash safety

- 2026-12-27: Done: ports `Transactions`, `EvidenceRepository`, `ProfileRepository`, `JobRepository` in `app.port`; JDBC adapters in `infra.persistence` with thread-bound transactions that roll back fully when a joined part fails. `domain.job` added early (`Job`, `JobRequirement`); `WorkArrangement` moved there. `restore` methods allowed only from persistence (ArchUnit). `CrashConsistencyIT` kills a child JVM: consistency held from the start, but jobs reported as committed were lost, so `WRITE_DELAY=0` was set; then 50 of 50 kills passed (decision 0004). Default build 273 tests in 50 s. Next: phase 7 review, then phase 8 (setup, unlock, Ollama health). Blocked: nothing.

## Phase 8: Setup, unlock and Ollama health

- 2026-12-28: Done: the product owner confirmed D1 (warn, tick "I understand", say export will be in Settings) and a 12-character passphrase with no character-class rules (decision 0005). Ports `OllamaHealth`, `Vaults`, `VaultSession`, `AppConfigStore`, `SettingsRepository`; use cases `CheckOllama`, `CompleteSetup`, `Unlock`, `ManageOllamaSettings` in `app.setup`. Adapters `OllamaHealthCheck` (`/api/tags`, no proxy), `H2Vaults`, `PropertiesAppConfigStore` (only the data folder outside the vault), `JdbcSettingsRepository` with migration V2. Setup wizard, unlock screen and main window with the Ollama banner and settings; view models tested with plain JUnit, wiring with TestFX against a real vault. Setup finishes with Ollama down (V14). Next: phase 8 review, then phase 9 (knowledge base view). Blocked: nothing.

## Phase 9: Knowledge base view

- 2026-12-29: Done: restored the phase 7 and 8 commit `77a36fc` (left dangling when `master` was removed) and fast-forwarded `main` to it, at the product owner's request. `JobTargets` in `domain.profile` (SRS-30) with `TargetsRepository` and migration V3 (order for roles and locations, a table for work arrangements). Use cases `ManageEvidence`, `EvidenceFilter`, `ManageProfile` in `app.knowledge`, each change taking a `UserEdit`. Main window now has tabs: knowledge base (filter, add, edit, confirm, delete with a confirmation prompt; source and status on every row), profile (structured fields and targets) and settings. `KnowledgeBaseFlowTest` does every action with the keyboard alone against a real vault; text areas move focus on Tab. Next: phase 9 review, then phase 10 (document import). Retrieval index updates on edit and delete (SRS-11) wait for the index in phase 15. Blocked: nothing.

## Phase 10: Document import

- 2026-12-29: Done: PDFBox 3.0.8 added. `DocumentFileReader` reads PDF and DOCX in memory and refuses other, damaged, empty and oversized files. `EvidenceSplitter` rules (headings, bullets, skills lists, date ranges, contact lines left out) and `ImportDocument` save new items as Inferred with the file as source, skip items already present, and return employment, education and certification suggestions. The original file is kept in the vault (migration V4). Import button in the knowledge base tab and suggestions to add or dismiss in the Profile tab. The plaintext scan still finds nothing after an import. Synthetic files are generated at test time (decision 0006, proposed). Fixed the TestFX keyboard helper, which depended on an earlier test having clicked. Next: phase 10 review with decision 0006, then phase 11 (GitHub import and credentials). Blocked: the real labeled resumes (O1) for checking the rules.

## Phase 11: GitHub import and credentials

- 2026-12-29: Done: `HttpGateway` port with `JdkHttpGateway` and the `RecordingHttpGateway` double. `CredentialStore` in the vault (migration V5); `ManageGitHubAccount` keeps the user name and token there and never shows the token back. `GitHubApiClient` lists the account's repositories and reads only the ticked ones (metadata, languages, README); rate limits are reported, not retried. `ImportRepositories` turns each into an Inferred project item and language skills, skipping known items. Settings has the GitHub account; the knowledge base tab has the repository picker. `ImportRepositoriesTest` and `GitHubFlowTest` show no request for the unticked repository; `CredentialStorageIT` finds the token in no file outside the vault (decision 0007, proposed). Default build 476 tests in about 2 min 20 s; the TestFX keyboard flows take most of the added time. Next: phase 11 review with decision 0007, then phase 12 (job intake and deduplication). Blocked: nothing.

## Phase 12: Job intake and deduplication

- 2026-12-29: Done: `ListingNormalizer`, `JobUrls` (A4) and `JobDeduplicator` (A5) in `domain.job`; title and company may be not stated (migration V6). `JobIntake` saves pasted listings unless they repeat a stored source identifier or URL, and reports possible duplicates; `ManageJobs` lists jobs and flags and, with a `UserEdit`, marks a pair "Not a duplicate" or merges it. Flags are computed from the stored jobs; the "Not a duplicate" pairs and the identities of merged jobs are stored (`JdbcDuplicateReviews`), so a merged listing fetched again is still a duplicate. The `normalized_url` column is now filled, and the unique constraints are tested. The Jobs tab has the paste form, the job table and the review buttons; `JobIntakeFlowTest` pastes a job twice and a near-duplicate once, then merges, by keyboard. Every item in test list 6.3 is checked; V3 passes in `DuplicateImportIT` (decision 0008, proposed). Default build 549 tests in about 2 min; traceability 33 of 92. Next: phase 12 review with decision 0008, then phase 13 (job sources and permitted discovery). Blocked: nothing.

## Phase 13: Job sources and permitted discovery

- 2026-12-29: Done: Rome 2.2.0 and Jsoup 1.24.1 added. Source list in `domain.source` with `ManageSources` (permission takes a `UserEdit`) and `JdbcSourceRepository` (migration V7). `DiscoverJobs` fetches only permitted sources, by plain GETs through a gateway that returns redirects instead of following them. It stops at login redirects, password pages, CAPTCHAs and 403s, keeps each source's interval across runs, and honours `Retry-After` on 429. Listings go through `JobIntake`. `RssJobSource` (RSS and Atom) and `CareerPageJobSource` (schema.org JobPosting) read pages; readers cannot make requests. The Jobs tab has a source panel, "Run discovery now" and the run log; `DiscoveryFlowTest` adds a permitted fixture feed and an unpermitted board by keyboard and finds no request to the board. Test list 6.8 is checked; V6 passes (decision 0009, proposed). Default build 593 tests in about 2 min; traceability 38 of 92. Next: phase 13 review with decision 0009, then phase 14 (requirement extraction). Storing runs waits for phase 21. Blocked: nothing.
