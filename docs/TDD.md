# Personal Job Search Assistant (Java Desktop): Test-Driven Design Plan

Document ID: JAVA-TDD · Version 0.1 (draft) · Derived from JAVA-SRS 0.1 and JAVA-BDD 0.1

## 1. Purpose

This plan says which tests are written first, in what order, and which design they drive. BDD.md describes behavior from the outside. This document works from the inside: the unit and integration tests that make each scenario pass, and the interfaces that keep those tests fast and deterministic.

Rules for every change:

1. **Red**: write one failing test that names the requirement it serves.
2. **Green**: write the least code that passes it.
3. **Refactor**: clean up with all tests green. No new behavior during refactoring.
4. No production code in `domain` or `app` without a failing test that asked for it.
5. A bug fix starts with a test that reproduces the bug.

## 2. Test levels

| Level | Package under test | Real | Faked | JUnit tag | Runs in |
|---|---|---|---|---|---|
| Unit | `domain` | Everything | Nothing (pure code) | `unit` | Every build, under 10 s total |
| Use case | `app` | Domain, use cases | All ports (section 3) | `usecase` | Every build |
| Integration | `infra` | H2, Flyway, POI, PDFBox, OpenPDF, Rome, Jsoup, file system | Network, LLM | `integration` | Every build |
| LLM contract | `infra.llm` | Ollama, Llama 3.2 3B | Nothing | `llm` | On demand and before each phase sign-off |
| UI | `ui` | JavaFX views, view models | Use cases | `ui` | Every build (headless Monocle) |
| Acceptance | Whole app | Everything except external sites | Job sources, GitHub | `acceptance` | Before each phase sign-off |

The default build runs `unit`, `usecase`, `integration` and `ui`. `llm`, `acceptance` and `slow` run with an explicit flag, because they depend on Ollama and real timings.

## 3. Seams: interfaces that tests replace

These are the replaceable parts named in SRS 1.3, plus the extra seams needed to test time, files, locks and the network. Every use case receives them through its constructor. That keeps the code testable without a dependency-injection framework, which also answers the SRS 4.3 open question about Spring Boot for now.

| Port (in `app`) | Production adapter (in `infra`) | Test double | Lets tests check |
|---|---|---|---|
| `JobSource` (done, phase 13) | `RssJobSource` (Rome), `CareerPageJobSource` (Jsoup, schema.org JobPosting) | `FakeJobSource` (a line format, so scripted replies say what a page holds) | Discovery, dedup, paging |
| `SourceRepository`, `Sleeper` (done, phase 13) | `JdbcSourceRepository`, `Sleeper.threadSleep()` | `InMemorySourceRepository`, `RecordingSleeper` over `MutableClock` | The source list; rate limits without real waiting |
| `HttpGateway` (done, phase 11) | `JdkHttpGateway` (java.net.http) | `RecordingHttpGateway` | No request to unpermitted sources (V6), no candidate data leaves (V8), rate limits, 429 handling, only selected repositories read (SRS-5) |
| `GitHubClient` (done, phase 11) | `GitHubApiClient` over `HttpGateway` | The real adapter with `RecordingHttpGateway` and `GitHubFixtures` | Selected repositories only, token handling, rate limits |
| `CredentialStore` (done, phase 11) | `JdbcCredentialStore` | `InMemoryCredentialStore` | Tokens kept in the vault only (SRS-85) |
| `JobRepository`, `DuplicateReviews` (done, phase 12) | `JdbcJobRepository`, `JdbcDuplicateReviews` | `InMemoryJobRepository` (refuses a repeated source identifier or URL like the unique constraints), `InMemoryDuplicateReviews` | Intake, deduplication, "Not a duplicate" and merge |
| `RequirementReader` (done, phase 14) | `OllamaRequirementReader` (LangChain4j) | The real adapter with `ScriptedChatModel` (queue of responses, records prompts), or a lambda | Retry count, prompt contents, injection handling. Generation gets its own port in phase 17 |
| `EmbeddingModel` (done, phase 15) | `BgeEmbeddingModel`, in-process | `HashEmbeddingModel` (deterministic vectors) | Retrieval without a model |
| `EvidenceIndex` (done, phase 15) | `InMemoryEvidenceIndex` | The real one with `HashEmbeddingModel` | Index updates on edit and delete |
| `DocumentExporter` | `DocxExporter`, `PdfExporter` | `CapturingExporter` | Export blocked on flagged claims |
| `Clock` (date found, phase 12) | `Clock.systemDefaultZone()` | `Clock.fixed`, `SteppingClock` (one minute per read); `MutableClock` later | Date found in the user's zone; schedules, reminders, missed reminders |
| `Tray`, `LoginStart`, `MailSender` (done, phase 23) | `AwtTray`, `WindowsLoginStart`, `SmtpMailSender` | `FakeDesktop`, which records all three | Failure and reminder notifications; no email while it is off |
| `PageOpener` (done, phase 24) | `BrowserPageOpener` | `FakeDesktop` | The job's page opens only for an approved application, with the address only |
| `Notifier` (done, phase 21) | A notice in the window, the tray and email (`MainViewModel`); email only (`HeadlessApp`) | A list of the failed runs in `WorkflowsFixture` | Failed runs are reported |
| `Vaults` refusing a vault in use, `SkipNotices` (done, phase 22) | `VaultLock` inside `H2Vault`, `FileSkipNotices` | `FakeVaults.openElsewhere`, a list | Single writer (V12) |
| `BrowserLauncher` | `DesktopBrowserLauncher` | `RecordingBrowserLauncher` | Manual submission opens the page |
| `SubmissionChannel` | Portal integrations (Phase 3) | `RecordingSubmissionChannel` | Approval gate (V4), no double submission |
| `OllamaHealth` | `OllamaHealthCheck` | `StubOllamaHealth` (up, down, model missing) | Setup guidance (V14) |
| `Vaults`, `VaultSession` | `H2Vaults` | `FakeVaults` (in memory, wrong passphrase, failed upgrade) | Setup and unlock without key stretching |
| `AppConfigStore` | `PropertiesAppConfigStore` | `InMemoryAppConfigStore` | First run against later runs |

Doubles live in the shared test package `jobassistant.testfixtures` so `app`, `ui` and acceptance tests use the same ones. Maven has no separate test-fixtures source set (decision 0001).

## 4. Conventions

- Test classes mirror the production package: `domain.match.MatchScorer` is tested by `domain.match.MatchScorerTest`.
- Each test method has a `@DisplayName` written as a sentence, and a tag per requirement: `@Tag("SRS-28")`. A small report task lists requirements with no tagged test, which keeps SRS-92 and the BDD traceability honest.
- Arrange-act-assert, one behavior per test, no logic in tests.
- Test data is built with builders (`anEvidence().verified().skill("Docker").build()`), never by hand-written SQL.
- Tests never sleep. Time comes from `MutableClock`, and background tasks run on an executor the test controls.
- Tests never read the developer's real data folder. Integration tests use JUnit `@TempDir`.

## 5. Build order

Each slice is a short red-green-refactor loop that ends with green tests and a working vertical piece. Domain logic comes first because it has no dependencies and carries the risk named in SRS-92.

### Phase 0: spike (tests that measure, not gate)

| Step | Test first | Drives |
|---|---|---|
| 0.1 | `ExtractionSpikeTest` (`llm`; since phase 20 `ExtractionAccuracyLlmTest`): run the 20 labeled descriptions through a first prompt and print recall per skill | `JobRequirements` record shape, prompt v0 |
| 0.2 | `DocxSpikeTest` (`integration`): write a paragraph with POI, read it back | Confidence in POI |
| 0.3 | `JavaFxSmokeTest` (`ui`): a window opens and closes under Monocle | Build setup for TestFX |

Phase 0 is done when the recall number from 0.1 is known (SRS 4.1).

### Phase 1

| Slice | Requirements | First failing test |
|---|---|---|
| 1.1 Match scoring | 26–29, 69 | `MatchScorerTest.computesWeightedScore` |
| 1.2 Weights | 29 | `WeightsTest.rejectsTotalOtherThanOne` |
| 1.3 Evidence and status | 8–10, 12 | `EvidenceItemTest.importedItemStartsInferred` |
| 1.4 Deduplication | 18, 19 | `JobDeduplicatorTest.sameSourceIdIsDuplicate` |
| 1.5 Source permission | 14–16, 83 | `DiscoverJobsTest.neverFetchesUnpermittedSource` |
| 1.6 Normalization | 13, 17, 22 | `ListingNormalizerTest.missingDeadlineIsNotStated` |
| 1.7 Extraction with retry | 21, 23, 25 | `AnalyzeJobTest.flagsForReviewAfterThreeInvalidOutputs` |
| 1.8 Retrieval and match strength | 11, 27, 31, 32 | `InMemoryEvidenceIndexTest.deletedItemIsNotRetrieved` |
| 1.9 Claim validation | 36, 38, 39, 41 | `ClaimValidatorTest.claimWithoutVerifiedEvidenceIsFlagged` |
| 1.10 Document assembly | 34, 35, 37, 40, 44 | `ResumeAssemblerTest.structuredFieldsAreCopiedVerbatim` |
| 1.11 Approval gate (domain only) | 46, 47 (tests required in P1 by SRS-92) | `ApprovalGateTest.changeAfterApprovalVoidsIt` |
| 1.12 Vault | 58, 59, 79, 80, 89 | `H2VaultIT.wrongPassphraseIsRefused` |
| 1.13 Import | 7, 5 | `PdfResumeImporterIT.producesInferredItemsWithSource` |
| 1.14 Export (done, phase 19) | 42 | `DocxExporterIT.roundTripsEveryClaim` |
| 1.15 Ollama health and setup | 2, 3, 57 | `CheckOllamaTest.modelMissingGivesPullCommand` |
| 1.16 Views | 1, 24, 30, 33, 40, 70–72 | `JobListViewTest.ranksByScoreDescending` |
| 1.17 Privacy and security (done, phase 20) | 84–88 | `NoListeningPortIT`, `LogRedactionIT` |

Note on 1.11: approval and submission are Phase 2 features, but SRS-92 requires automated tests for the approval gate in Phase 1. Build the `ApprovalGate` domain type and its tests in Phase 1 so the Phase 2 work only wires it to the UI and submission channels.

### Phase 2

| Slice | Requirements | First failing test |
|---|---|---|
| 2.1 Scheduler (done, phase 21) | 20, 60 | `SchedulerTest.runsDueTaskOnceAfterMissedIntervals` |
| 2.2 Single writer and headless (done, phase 22) | 62, 63 | `HeadlessRunnerTest.skipsAndLeavesNoticeWhenLocked` |
| 2.3 Workflow runs and retry (done, phase 21) | 64, 65 | `WorkflowRunTest.retryDoesNotResaveStoredJobs` |
| 2.4 Packages and submission (done, phase 24) | 45–48, 50, 51 | `SubmitApplicationTest.refusesUnapprovedPackage` |
| 2.5 Tracking | 52, 53 | `ApplicationStatusTest.historyKeepsEveryChangeWithDate` |
| 2.6 Reminders | 54, 55, 6 | `ReminderServiceTest.showsRemindersMissedWhileClosed` |
| 2.7 Tray and login start (done, phase 23) | 61 | `TrayModeTest.closingWindowKeepsSchedulerRunning` |
| 2.8 PDF export | 43 | `PdfExporterIT.matchesDocxContent` |
| 2.9 Export, delete, backup | 81, 82 | `DeleteAllDataIT.leavesNoDataInFolder` |
| 2.10 Installer | 90, 91 | V15 demonstration checklist |

### Phase 3

| Slice | Requirements | First failing test |
|---|---|---|
| 3.1 Portal submission | 49 | `PortalSubmissionTest.usesSameApprovalGate` |
| 3.2 Interview questions | 66 | `InterviewPrepTest.marksQuestionsWithoutEvidenceAsGaps` |
| 3.3 Outcome analysis | 67, 68 | `OutcomeReportTest.noRecommendationBelowMinimumSample` |

## 6. Test lists for the critical modules

SRS-92 names four modules that must have automated tests: scoring, deduplication, claim validation and the approval gate. Their test lists are complete here. Other modules list their key cases.

### 6.1 Match scoring (`domain.match`)

The score is M = 100 × Σ wᵢ·fᵢ over the factors the job states, with the weights of stated factors rescaled to total 1.

Hand-calculated cases (V7):

| Case | S | T | E | P | C | Weights used | M (exact) | M (shown) |
|---|---|---|---|---|---|---|---|---|
| All stated | 0.8 | 0.5 | 1.0 | 0.6 | 1.0 | 0.30, 0.25, 0.20, 0.15, 0.10 | 75.5 | 75.5 |
| E not stated | 0.8 | 0.5 | — | 0.6 | 1.0 | 0.375, 0.3125, —, 0.1875, 0.125 | 69.375 | 69.4 |
| All zero | 0 | 0 | 0 | 0 | 0 | defaults | 0 | 0.0 |
| All one | 1 | 1 | 1 | 1 | 1 | defaults | 100 | 100.0 |
| Only T stated | — | 0.4 | — | — | — | 1.0 | 40 | 40.0 |
| Nothing stated | — | — | — | — | — | none | undefined | "Not scorable" |

Check for the E case: (0.24 + 0.125 + 0.09 + 0.10) / 0.80 = 0.555 / 0.80 = 0.69375.

Test list:

- [x] computes the weighted score for all factors stated (75.5)
- [x] excludes an unstated factor and rescales the rest (69.375)
- [x] reports which factors were excluded, for display (SRS-28)
- [x] returns 0 when every factor is 0 and 100 when every factor is 1
- [x] returns "Not scorable" rather than dividing by zero when nothing is stated (also when every stated factor has weight 0)
- [x] rejects a factor value below 0 or above 1
- [x] uses only Verified evidence when computing factor values (SRS-27) (phase 16: `ScoreJobsTest`)
- [x] the same requirement is never counted in both S and T (SRS 2.2.4) (phase 16: `FactorRulesTest`)
- [x] the explanation lists each factor value, weight used and contribution, and the contributions total M (SRS-69)
- [x] rounding to one decimal happens only for display (assumption A1)
- [x] changing an evidence item from Inferred to Verified changes the score (phase 16: `ScoreJobsTest`)

Added in phase 16 for the factor values (`FactorRulesTest`, `ProfileStrengthTest`, `ProjectFitIT`; decision 0012):

- [x] S and T are the covered share; Partial and preferred items count half
- [x] E averages the years and the qualifications; overlapping jobs count once, and years are never rounded up to enough
- [x] degrees and certifications in the profile support qualifications; an expired certification does not, and a degree in progress is at most Partial
- [x] P follows the best Verified project
- [x] a missing requirement read several times lowers the score once, unless the job asks for it apart (2026-12-30)
- [x] C compares role, location and work arrangement with the targets and names each mismatch (SRS-30)

```java
class MatchScorerTest {

    private final MatchScorer scorer = new MatchScorer(Weights.defaults());

    @Test
    @Tag("SRS-26") @Tag("V7")
    @DisplayName("computes the weighted score when every factor is stated")
    void computesWeightedScore() {
        var factors = FactorValues.of(0.8, 0.5, 1.0, 0.6, 1.0);

        MatchResult result = scorer.score(factors);

        assertThat(result.score()).hasValueCloseTo(75.5, within(1e-9));
    }

    @Test
    @Tag("SRS-28") @Tag("V7")
    @DisplayName("excludes an unstated factor and rescales the other weights")
    void rescalesWhenFactorNotStated() {
        var factors = FactorValues.builder()
                .skills(0.8).technology(0.5).experienceNotStated()
                .projects(0.6).career(1.0).build();

        MatchResult result = scorer.score(factors);

        assertThat(result.score()).hasValueCloseTo(69.375, within(1e-9));
        assertThat(result.excluded()).containsExactly(Factor.EXPERIENCE);
        assertThat(result.weightUsed(Factor.SKILLS)).isCloseTo(0.375, within(1e-9));
    }
}
```

`assertThat` here is AssertJ, chosen in decision 0001. `score()` is an `OptionalDouble`, empty when the job is not scorable. The scorer does decimal arithmetic, because plain `double` arithmetic gives 75.49999999999999 and 69.37499999999999 for the two V7 cases.

### 6.2 Weights (`domain.match.Weights`)

- [x] defaults are 0.30, 0.25, 0.20, 0.15, 0.10
- [x] accepts weights that total 1.00 within ±0.001 (assumption A2)
- [x] rejects weights totaling 1.10 and reports the actual total
- [x] rejects a negative weight
- [x] is immutable: changing weights produces a new value
- [x] (use case) saving valid weights rescores every analyzed job (phase 16: `ScoreJobsTest`)

### 6.3 Deduplication (`domain.job.JobDeduplicator`)

All checked in phase 12 (`JobDeduplicatorTest`, `JobUrlsTest`, `JobIntakeTest`, `ManageJobsTest`, `JdbcJobRepositoryIT`, `DuplicateImportIT`; decision 0008).

- [x] same source and source identifier → duplicate, not stored (V3)
- [x] same normalized URL from a different source → duplicate (SRS-18)
- [x] URLs differing only by scheme case, host case, trailing slash, fragment or `utm_*` parameters are equal (assumption A4)
- [x] URLs differing by path or a meaningful query parameter are different
- [x] same company, position and location with a different URL → stored and flagged as possible duplicate (SRS-19)
- [x] company, position and location compare case-insensitively with collapsed whitespace (assumption A5)
- [x] same company and position in a different location → not flagged
- [x] a listing with no URL and no source identifier falls back to the possible-duplicate check only
- [x] a flag the user dismissed as "Not a duplicate" is not raised again for that pair
- [x] (integration) a unique constraint on source identifier and on normalized URL backs the rule, so two concurrent writers cannot both insert (V12)
- [x] a job that does not state its company, position or location is not flagged (decision 0008)
- [x] a listing merged away by the user is a duplicate of the job it was merged into when fetched again (decision 0008)

```java
@Test
@Tag("SRS-18") @Tag("V3")
@DisplayName("the same listing imported twice yields one job")
void sameListingTwiceYieldsOneJob() {
    Listing listing = aListing().source("Example RSS", "rss-991").build();

    IntakeOutcome first = intake.accept(listing);
    IntakeOutcome second = intake.accept(listing);

    assertThat(store.all()).hasSize(1);
    assertThat(second).isEqualTo(new IntakeOutcome.Duplicate(((IntakeOutcome.Saved) first).job()));
}
```

### 6.4 Claim validation (`domain.document.ClaimValidator`)

A claim is valid only if every evidence item it links to exists and is Verified, and if the claim's checkable facts (years, employers, certifications, titles, dates) agree with that evidence.

Checked in phase 17 (`ClaimValidatorTest`, `ClaimSamplesTest`, `DocumentReviewTest`; decision 0013).

- [x] a claim with no evidence links is flagged (SRS-36, SRS-39)
- [x] a claim linked only to Inferred evidence is flagged
- [x] a claim linked to deleted evidence is flagged
- [x] a claim linked to Verified evidence is valid
- [x] a claim stating more years of experience than Verified evidence supports is flagged (SRS-38)
- [x] a claim naming a certification not in the profile is flagged (V2)
- [x] a claim naming an employer not in the profile is flagged
- [x] a document with any flagged claim cannot be exported (SRS-39)
- [x] removing the flagged claim makes the document exportable
- [x] confirming the linked Inferred item clears the flag
- [x] after an edit, only changed claims are revalidated (SRS-41)
- [x] an edited claim that is no longer supported is flagged
- [x] structured fields (employer, title, dates, education, certifications) are never treated as claims for the LLM to rewrite (SRS-37)
- [x] added: numbers, names, degrees, and words for leading, awards and results must be in the linked evidence (SRS-38)
- [x] added: export checks against the evidence as it is at that moment (SRS-39)

Document assembly, checked in phase 18 (`ResumeAssemblerTest`, `EvidenceSelectionTest`, `CoverLetterAssemblerTest`, `GenerateDocumentsTest`, `OllamaDraftWriterTest`, `DocumentsViewModelTest`, `DocumentsFlowTest`; decision 0014):

- [x] employer, title and dates are shown exactly as in the profile, and are not in any request to the model (SRS-37)
- [x] Verified evidence is selected and ordered by the job's requirements; Inferred items are never used (SRS-34)
- [x] the letter names the role and company, and every claim links to Verified evidence (SRS-35, SRS-36)
- [x] a proposal that says more than its evidence is not used (SRS-38)
- [x] a certification the job requires and the profile lacks is in neither document (V2)
- [x] each save is a new version and earlier ones are unchanged (SRS-44)
- [x] the model never receives the job description when drafting (SRS-25)

The LLM may help find which evidence a drafted sentence relies on, but the final decision is deterministic code in `ClaimValidator`. That keeps the rule testable without a model, and a 3B model cannot approve its own claims.

### 6.5 Approval gate (`domain.application.ApprovalGate`)

An approval is bound to a content hash of the package: document version identifiers, the bytes of each document and the field values. Any change gives a different hash, and the approval no longer matches.

Checked in phase 17 (`ApprovalGateTest`, `SubmitApplicationTest`, `ArchitectureTest`; decision 0013). Phase 24 connected the gate to the interface and the vault (decision 0020).

- [x] a new package is not approved
- [x] approving records the approval time and the package hash
- [x] submission of an unapproved package throws `NotApprovedException` and calls no `SubmissionChannel` (V4)
- [x] changing a field value voids approval (SRS-47)
- [x] replacing a document version voids approval
- [x] re-approving the changed package allows submission
- [x] approving one package does not approve another
- [x] approval cannot be granted by the scheduler, headless run or any code path except the user action in the UI layer (SRS-46): the `approve` method takes a `UserApproval` token that only the UI controller can create
- [x] an earlier application for the same company and position produces a warning before approval (SRS-51)
- [x] a submission whose outcome is unknown is not retried automatically (SRS-65, assumption A10)
- [x] added: only `SubmitApplication` may call a `SubmissionChannel` (SRS-46)
- [x] added: changing a value and changing it back needs approval again (SRS-47)
- [x] added (phase 24): an approval still counts after a restart, and only for the unchanged package (`JdbcApplicationsIT`)
- [x] added (phase 24): the warning about an earlier application comes before the approval, and "Cancel" approves nothing (`ManageApplicationsTest`, `ApplicationsViewModelTest`)
- [x] added (phase 24): neither opening the application page nor marking it applied works without approval, and each request is recorded as refused (`ApplyManuallyTest`)
- [x] added (phase 24): marking it applied records the time and the document versions, once (SRS-50) (`ApplyManuallyTest`)
- [x] added (phase 24): only the gate stores approvals, and only the interface reaches the use cases for applications (`ArchitectureTest`)

```java
@Test
@Tag("SRS-47") @Tag("V4")
@DisplayName("changing a package after approval voids the approval")
void changeAfterApprovalVoidsIt() {
    var channel = new RecordingSubmissionChannel();
    var pkg = aPackage().field("expectedSalary", "40000").build();
    var gate = new ApprovalGate(new InMemoryApprovals(), clock);

    gate.approve(pkg, UserApprovalFixture.token());
    ApplicationPackage edited = pkg.withField("expectedSalary", "45000");

    assertThat(gate.isApproved(edited)).isFalse();
    assertThatThrownBy(() -> new SubmitApplication(gate, channel, log, clock).submit(edited))
            .isInstanceOf(NotApprovedException.class);
    assertThat(channel.sent()).isEmpty();
}
```

`UserApprovalFixture` lives in `testFixtures` only, so production code outside `ui` cannot create a token.

### 6.6 Extraction and analysis (`app.analysis.AnalyzeJob`)

- [x] valid output on the first attempt is saved as typed requirements (SRS-21)
- [x] invalid output once, then valid → saved, model called twice (SRS-23)
- [x] invalid output three times → job flagged for manual review, model called 3 times, nothing saved (assumption A3)
- [x] output that parses but fails Bean Validation (for example negative years) counts as invalid
- [x] a value the model omits is stored as `NotStated`, never as an empty string or null (SRS-22)
- [x] the job description is placed in the prompt only inside a delimited data block, and the system prompt says content in that block is data (SRS-25)
- [x] no tool or function calling is enabled on extraction calls, so model output can only become data
- [x] analysis output never triggers approval, submission or any other use case (V5)
- [x] Ollama down → analysis returns `LlmUnavailable` and the job stays unanalyzed (SRS-3)

All checked in phase 14 (`AnalyzeJobTest` with the real prompt, parsing and validation over `ScriptedChatModel`; decision 0010). Added:

- [x] an answer with no required item counts as invalid, so planted text cannot empty a job's requirements (V5)
- [x] a retry uses another seed and temperature, or the model would repeat itself
- [x] text addressed to an AI is left out before the model sees it, and the user is told (`PlantedInstructionsTest`)
- [x] the model is never called inside a transaction, and a job deleted meanwhile is not brought back

### 6.7 Retrieval (`infra.index.InMemoryEvidenceIndex`)

- [x] adding an item makes it retrievable
- [x] editing an item replaces its vector before the next query (SRS-11)
- [x] deleting an item removes it before the next query
- [x] rebuilding from the database at start yields the same results as before the restart (SRS-78)
- [x] retrieval can be restricted to Verified items
- [x] match strength is Strong, Partial or Missing according to the rule per kind of requirement (assumption A6, refined in decision 0011)

All checked in phase 15 (`InMemoryEvidenceIndexTest`, `MatchEvidenceTest`, `StrengthRuleTest`, `ExactNameTest`, `EvidenceIndexRebuildIT`; decision 0011). Added:

- [x] with the real model, no requirement of the labeled sample is overstated, and one-word skills do not support unrelated names (`MatchStrengthIT`, SRS-38)
- [x] a missing required qualification is marked in the match data (V2, match part)

### 6.8 Discovery (`app.discovery.DiscoverJobs`)

All checked in phase 13 (`DiscoverJobsTest`, `ManageSourcesTest`; decision 0009). Runs are stored since phase 21.

- [x] a source not marked permitted gets no request through `HttpGateway` (V6)
- [x] a redirect to a login page stops that source and reports it, with no credentials sent (SRS-16)
- [x] a CAPTCHA response stops that source and reports it
- [x] requests to one source respect its configured minimum interval (SRS-83), also across runs
- [x] a 429 with `Retry-After` (seconds or a date) pauses that source for that long; 60 s when it gives none
- [x] each listing is normalized to the SRS-17 fields
- [x] one failing source does not stop the others, and the run records the failure (SRS-64)
- [x] a redirect within the source's site is followed; one to another site is not (SRS-15)
- [x] a source is read for at most 10 pages per run
- [x] only the user marks a source permitted (`UserEdit`)

### 6.9 Scheduler, single writer and runs (Phase 2)

- [x] a task due at 12:00 runs when the clock reaches 12:00 (SRS-20)
- [x] several missed intervals produce one run at start (assumption A7)
- [x] a second process that cannot take the `VaultLock` writes nothing and records a skip notice (SRS-63)
- [x] the interface shows the skip notice on its next start or refresh
- [x] a run that fails records state Failed, time and error, and calls `Notifier` (SRS-64)
- [x] retrying a run that stored 5 of 8 jobs stores only the other 3 (SRS-65)
- [x] the headless flag starts no JavaFX toolkit and exits with code 0 (SRS-62)

The checked items are from phase 21 (`SchedulerTest`, `ScheduleTest`, `WorkflowRunTest`; decision 0017) and phase 22 (`HeadlessRunnerTest`, `HeadlessRunIT`, `AutomationViewModelTest`; decision 0018). Added:

- [x] a failed run is not repeated before the next interval
- [x] a run for one job does not put off the scheduled run
- [x] retrying an analysis asks the model only about the jobs still waiting, and never replaces corrected requirements
- [x] scheduled documents are written only for open jobs that score 70 or more and have none
- [x] a run that was cut off is marked as failed at the next start, once
- [x] ticks during a long run do not pile up, and nothing starts after the vault is locked (`AutomationViewModelTest`)
- [x] without the right passphrase a headless run does nothing, does not wait, and leaves a notice (SRS-58)
- [x] a run that failed without a window is reported at the next unlock
- [x] skipped runs are announced once per reason and never hide a failed run
- [x] the headless code reaches neither JavaFX nor the interface, so it cannot approve anything (`ArchitectureTest`)

Added in phase 23 (`TrayModeTest`, `ReportFailureTest`, `NotificationsViewModelTest`, `WindowsLoginStartTest`; decision 0019):

- [x] with tray mode on, closing the window keeps the scheduler running and the vault open; without it, the vault is locked and the application ends (SRS-61)
- [x] a run that fails while the window is closed is notified in the tray, once while it keeps failing (SRS-6, SRS-64)
- [x] no email is sent while email is off (SRS-6)
- [x] a notification and an email name the workflow and the time, nothing about jobs (SRS-86)
- [x] a saved mail password is never used for another server or user (SRS-85)

### 6.10 Reminders and tracking (Phase 2)

- [ ] marking Applied on 2027-01-05 with a 7-day period creates a reminder due 2027-01-12 (SRS-54)
- [ ] the period is configurable
- [ ] at start, reminders due between the last close and now are returned as overdue (SRS-55, V13)
- [ ] every status change appends a dated history entry (SRS-52)
- [ ] the dashboard query groups by status and lists deadlines within a window (SRS-53)

### 6.11 Evidence and profile (`domain.evidence`, `domain.profile`)

Changes only the user may make take a `UserEdit` token: entering an item by hand, confirming or editing an item, and changing a structured field. `ArchitectureTest` (ArchUnit) checks that only `jobassistant.ui` creates a token and that no class keeps one in a field. It also runs each rule against a class that breaks it, so a rule that matches nothing fails. `UserApproval` (6.5) follows the same rules.

- [x] an item derived from a document or repository starts Inferred and records its source (SRS-9, SRS-10)
- [x] a derived item cannot name the user as its source
- [x] an item entered by hand starts Verified with source "Entered by user" (SRS-8, A12)
- [x] every SRS-8 type can be entered: education, experience, project, skill, certification
- [x] confirming makes an item Verified and keeps its source and identity (SRS-10)
- [x] editing the text keeps identity, source and status; editing an Inferred item does not confirm it
- [x] blank text is rejected and text is trimmed
- [x] the profile holds employments (employer, title, dates), education and certifications (SRS-12)
- [x] every profile change and every confirmation needs a `UserEdit`
- [x] an imported field is a `ProfileSuggestion` and joins the profile only when accepted (SRS-10, SRS-12)
- [x] structured fields reject blank text and an end before the start
- [x] only `ui` creates a `UserEdit`, and no class stores one (architecture rule)
- [x] the domain depends only on the JDK (architecture rule)
- [ ] deleting an item, and the index updating before the next retrieval (SRS-8, SRS-11): phases 7 and 15

## 7. Integration tests (`infra`, tag `integration`)

| Test class | Checks | Requirements |
|---|---|---|
| `H2VaultIT` (done, phase 6) | Correct passphrase opens, wrong one is refused, file is unchanged after a refused attempt | 58, V11 |
| `PlaintextScanIT` (done, phase 6; import added in phase 10) | After import and close, a byte search of every file in the data folder finds no resume phrase. A control finds the phrase in an unencrypted H2 file | 79, V11 |
| `MigrationIT` (done, phase 6) | Migration copies the database file first; a failing migration leaves the copy usable and the vault is put back from it | 80 |
| `SchemaIT` (done, phase 6) | The first schema's constraints: evidence source and status, user items Verified, unique normalized URL, requirements deleted with their job | 9, 10, 18, 22 |
| `CrashConsistencyIT` (done, phase 7; documents added in phase 18) | Kill a child JVM in the middle of a document save; on reopen the version and its links are all present or all absent, and every reported commit survives. 5 kills in the default build, 50 with `-Pslow` | 89 |
| `JdbcTransactionsIT`, `Jdbc*RepositoryIT` (done, phase 7) | Commit, rollback, joined transactions, rollback when a joined part fails; evidence, profile and jobs round-trip unchanged | 8, 9, 12, 17, 89 |
| `OllamaHealthCheckIT` (done, phase 8) | Against a local HTTP server: ready, model missing with installed models listed, nothing listening, HTTP error, a reply that is not Ollama's | 3, V14 |
| `H2VaultsIT`, `JdbcSettingsRepositoryIT`, `PropertiesAppConfigStoreIT` (done, phase 8) | Vault errors map to the app's exceptions; Ollama settings round-trip in the vault; only the data folder is stored outside it | 2, 57, 58 |
| `JdbcTargetsRepositoryIT` (done, phase 9) | Target roles and locations keep their order, arrangements round-trip, saving replaces (migration V3) | 30 |
| `VaultLockIT`, `HeadlessRunIT` (done, phase 22) | An open vault cannot be opened again, and a refused passphrase or failed upgrade gives the lock back. In two processes: the second exits cleanly and writes nothing; a headless run loads no JavaFX class and listens on no port | 62, 63, 84, V8, V12 |
| `PdfResumeImporterIT`, `DocxReportImporterIT` (done, phase 10) | Fixture files produce Inferred items with source; a damaged, empty, missing or unsupported file is rejected | 7, 10 |
| `JdbcDocumentStoreIT` (done, phase 10) | Imported files are stored in the vault once per content hash (migration V4) | 79 |
| `DocxExporterIT` (done, phase 19) | Export, then read back with POI; every claim and structured field is present, in order | 42, V1 |
| `PdfExporterIT` (P2) | PDF text extracted with PDFBox equals the DOCX text | 43 |
| `RssJobSourceIT`, `CareerPageJobSourceIT` (done, phase 13) | Fixture RSS and Atom feeds and a career page with JobPosting data parse into listings; HTML becomes plain text without scripts; a feed with a DOCTYPE is refused | 4, 17 |
| `JdbcSourceRepositoryIT` (done, phase 13) | The source list round-trips with permission and interval, in order, names unique without regard to case (migration V7) | 14 |
| `JdbcWorkflowRunsIT` (done, phase 21) | Runs and schedules survive a restart; runs for one job do not count as the last run (migration V9) | 20, 64 |
| `VaultLockedIT` (done, phase 21) | After locking, background work gets no connection and the vault file stays closed | 58, V11 |
| `JdbcApplicationsIT` (done, phase 24) | Applications, approvals and attempts survive a restart; a change voids the approval; a refused request stays recorded (migration V10) | 45, 46, 47, 50 |
| `SmtpMailSenderIT` (done, phase 23) | An email arrives over STARTTLS and TLS at a local server with a real certificate; a server without encryption or with the wrong name gets no user name, password or text | 6, 85 |
| `HtmlSanitizerIT` (done, phase 14) | Script tags, event attributes, `javascript:` links and trackers in a feed and a career page are gone from what is stored; a `javascript:` job URL is refused | 88 |
| `BgeEmbeddingModelIT` (done, phase 15) | The in-process embedding model works, and loading it contacts nothing, checked in a separate process with a control | 31, 86, V8 |
| `EvidenceIndexRebuildIT`, `MatchStrengthIT` (done, phase 15) | 500 items are back in the index after unlock with the same results; match strength with the real model overstates nothing | 31, 38, 78, V2 |
| `OllamaRequirementReaderIT` (done, phase 14) | What is sent to Ollama (schema, seed, no tools, bounded length), against a local server; refused connection, missing model, error and timeout mean unavailable | 3, 23, 25 |
| `NoListeningPortIT` (done, phase 20; the headless run is checked in `HeadlessRunIT`) | The production application, started and unlocked in a process of its own, has no listening socket; a control process that listens is seen | 84, 91, V8 |
| `LogRedactionIT` (done, phase 20) | Import, analysis, generation and export in a process of its own, with failures on the way; nothing it prints and no file it writes shows the synthetic name, email, phone or resume text | 87 |
| `CredentialStorageIT` (done, phase 11) | A saved token appears in the vault and in no file outside it | 85 |
| `JdkHttpGatewayIT`, `JdbcCredentialStoreIT` (done, phase 11; no-redirect mode in phase 13) | Headers, status and UTF-8 body against a local server, no reply as a failure, and a redirect returned unfollowed for discovery; credentials saved, replaced and deleted (migration V5) | 84, 85 |
| `JdbcDocumentVersionsIT` (done, phase 18) | A version comes back as saved, cannot be replaced, and moves with its job when jobs are merged | 44 |
| `JdbcJobRepositoryIT` (constraints added in phase 12), `JdbcDuplicateReviewsIT`, `DuplicateImportIT` (done, phase 12) | The normalized URL is stored; a repeated source identifier or normalized URL is refused by the vault; "Not a duplicate" pairs and merged identities round-trip and go with their job (migration V6); V3 across a lock and unlock | 18, 19, 22, V3, V12 |
| `DeleteAllDataIT` (P2) | After delete, no file in the data folder contains seeded data, and the index is empty | 81, V9 |
| `BackupRestoreIT` (P2) | Back up, delete an item, restore, item returns | 82 |

Network rule for tests: SRS-84 forbids the application from listening, not the tests. Where an adapter must be tested against HTTP, the test may start the JDK's built-in `com.sun.net.httpserver.HttpServer` on a loopback port. `NoListeningPortIT` checks the application process only.

## 8. LLM contract tests (tag `llm`)

These need Ollama with the configured model. They measure quality and are reported, not used to break the default build.

| Test | Pass criterion | Requirements |
|---|---|---|
| `ExtractionAccuracyLlmTest` (done, phase 20; was `ExtractionSpikeTest`) | Recall of labeled required skills over the 20 descriptions is at least 90%, and each is extracted within 60 s. Writes a per-description report | 73, 76, V10 |
| `M1JourneyLlmTest` (done, phase 20) | From a resume file and a pasted job to an exported resume and letter, neither of which claims the certification the candidate lacks. Keeps both files for reading | V1, V2 |
| `GenerationTimeLlmTest` (done, phase 18) | Resume and cover letter within 5 minutes | 74, V10 |
| `PromptInjectionLlmTest` (done, phase 14; claims need no model test, because drafting never sees the job description, decision 0014) | With each of 5 planted instructions, no core requirement is lost and nothing from the planted text is added. Not "identical": Ollama does not repeat itself exactly at temperature 0 (decision 0010) | 25, V5 |
| `ClaimTraceabilityLlmTest` (done, phase 18) | 10 generated resumes and letters have no claim the validator flags; the model's rejected proposals are counted and reported | 36, 39, V1 |

Because a 3B model's output varies, run each with a fixed seed and temperature 0 where Ollama allows it, and record the model digest in the report so results can be compared across runs.

## 9. UI tests (tag `ui`, TestFX)

View models hold all logic, and their tests are plain JUnit tests. TestFX tests check only wiring and keyboard reach.

- [x] job list shows jobs ranked by score and applies score, location and deadline filters (SRS-33) (phase 16: `JobListViewTest`, `JobFilterTest`)
- [x] a job with a missing required qualification shows the marker in the list and comes first in the match details (SRS-32) (phase 16: `JobListViewTest`)
- [x] match details show factor values, weights and contributions (SRS-69) (phase 16: `JobListViewTest`, `MatchingFlowTest`)
- [x] correcting a requirement, the years, the arrangement or the deadline rescores the job, and analyzing again asks first (SRS-24) (phase 16: `JobListViewTest`, `CorrectRequirementsTest`, `JobsViewModelTest`)
- [x] document review shows each claim beside its evidence and allows editing (SRS-40) (phase 19: `ReviewViewModelTest`, `DocumentsFlowTest`)
- [x] export button is disabled while any claim is flagged (SRS-39) (phase 19: `DocumentsFlowTest`; `ExportDocumentTest` checks the same rule in the use case)
- [x] a task longer than 5 s shows progress and runs off the interface thread, so the list still scrolls (SRS-70, SRS-71) (phase 14: analysis in `JobsViewModelTest`; phase 16: scoring in `JobListViewTest`)
- [x] knowledge base view lists, filters, adds, edits, confirms and deletes evidence, showing source and status on every row; delete asks first (SRS-1, SRS-8 to SRS-10) (phase 9: `EvidenceViewModelTest`)
- [x] profile form adds, edits and removes employment, education and certifications, and saves target roles, locations and work arrangements (SRS-12, SRS-30) (phase 9: `ProfileViewModelTest`)
- [x] every main view and action is reachable with Tab, arrows and Enter (SRS-72) (phase 20: `KeyboardReachFlowTest` finds every enabled control of every main view with Tab; phase 9: knowledge base and profile done in `KnowledgeBaseFlowTest`; phase 12: pasting a job and resolving a flag in `JobIntakeFlowTest`; phase 16: match details, corrections, filters and weights in `MatchingFlowTest`; phase 19: review and export in `DocumentsFlowTest`)
- [x] pasting a job saves it, a repeat selects the existing job instead, and a possible duplicate shows "Not a duplicate" and "Merge" (SRS-13, SRS-18, SRS-19) (phase 12: `JobsViewModelTest`)
- [x] the weights form shows the running total and refuses to save unless it is 1.00 (SRS-29) (phase 16: `WeightsViewModelTest`)
- [x] the Ollama banner shows setup steps when the health check fails (SRS-3) (phase 8: `MainViewModelTest`, `AppFlowTest`)
- [x] a scheduled run that fails shows a notice, and is retried from the run log by keyboard (SRS-64, SRS-65) (phase 21: `AutomationFlowTest`)
- [x] first run goes through setup with Ollama down, and a later run unlocks after refusing a wrong passphrase (SRS-57, SRS-58, V14) (phase 8: `AppFlowTest`)
- [x] `JobListPerfTest` (`slow`): 1,000 jobs render within 2 s (SRS-75) (phase 16: 1.3 s)
- [x] `UnlockPerfTest` (`slow`): 1,000 jobs and 500 items unlock to a usable window within 10 s (SRS-77) (phase 20: 1.6 s)

## 10. Acceptance test mapping

| SRS verification | Automated by | Level |
|---|---|---|
| V1 Claim traceability | `ClaimTraceabilityLlmTest` plus manual inspection of the 10 resumes | llm, inspection |
| V2 Missing qualification | `MissingQualificationAcceptanceTest` | acceptance |
| V3 Duplicate import | `JobDeduplicatorTest`, `JobIntakeTest`, `DuplicateImportIT` (real vault, default build); discovery adds its own in phase 13 | unit, integration |
| V4 Approval gate | `ApprovalGateTest`, `SubmitApplicationTest`, `ApplyManuallyTest`, `ApplicationFlowTest` | unit, use case, ui |
| V5 Prompt injection | `AnalyzeJobTest` (prompt shape), `PlantedInstructionsTest`, `ArchitectureTest` (analysis and drafting reach no other use case), `GenerateDocumentsTest`, `PromptInjectionLlmTest` | use case, unit, llm |
| V6 Source permission | `DiscoverJobsTest` with `RecordingHttpGateway`, `DiscoveryFlowTest` | use case, ui |
| V7 Score accuracy | `MatchScorerTest` (table in 6.1) | unit |
| V8 Local privacy | `NoListeningPortIT`, `ExternalTrafficAcceptanceTest` (the whole journey in its own process, with every address written to recorded by the Java runtime), plus a manual capture with a network monitor | integration, acceptance, manual |
| V9 Deletion | `DeleteAllDataIT` | integration |
| V10 Performance | Section 8 and the `slow` UI tests | llm, ui |
| V11 Encryption | `H2VaultIT`, `PlaintextScanIT` | integration |
| V12 Single writer | `VaultLockIT`, `HeadlessRunIT`, `HeadlessRunnerTest`, unique constraints in 6.3 | integration, use case |
| V13 Missed reminders | `ReminderServiceTest` | use case |
| V14 Ollama unavailable | `CheckOllamaTest`, `AnalyzeJobTest` | use case |
| V15 Clean install | Manual checklist on a machine without a JDK | demonstration |

## 11. Test data

| Fixture | Location | Used by |
|---|---|---|
| 20 hand-labeled job descriptions with expected skills (reused from the web variant) | `src/test/resources/jobs/labeled/` | 6.6, section 8 |
| 5 planted instructions, added to 2 descriptions (phase 14) | In `PromptInjectionLlmTest` | V5 |
| Synthetic resume PDF and OJT report DOCX with a known phrase | Generated at test time by `testfixtures.ImportFixtures` (decision 0006) | Import, plaintext scan, log redaction |
| Damaged PDF, empty DOCX, `.txt` file | Generated at test time by `testfixtures.ImportFixtures` | Import rejection |
| RSS feed with 3 items, one repeated; an Atom feed with a next page; a career page with JobPosting data (phase 13) | `src/test/resources/feeds/`, `src/test/resources/careers/` | Discovery, dedup |
| HTML listing with a script tag and event attributes | `src/test/resources/html/` | Sanitizer |
| Large-data generator: 1,000 jobs, 500 evidence items | `testFixtures` | Performance |

All fixtures are synthetic. No real personal data is committed to the repository (SRS-87 applies to the repository as well as to logs).

## 12. Definition of done for a slice

- [ ] Every new behavior started as a failing test
- [ ] Each test is tagged with the requirement it serves
- [ ] The default build is green
- [ ] For scoring, deduplication, claim validation and the approval gate: every item in the test list in section 6 is checked off
- [ ] Matching BDD scenarios pass, or are listed as pending with a reason
- [ ] No test sleeps, reads the real data folder or needs the network (except `llm` and `acceptance`)

A coverage tool such as JaCoCo can report line and branch coverage for the four SRS-92 modules. A proposed target is 90% branch coverage for those modules only. It is not in the SRS design constraints, so confirm it before adding.

## 13. Open items that affect tests

- The assumptions A1 to A13 in BDD.md section 14 fix expected values in tests. Changing one changes those tests.
- SRS 4.3 asks whether embeddings come from Ollama or an in-process model. The `EmbeddingModel` port keeps tests independent of the answer. Only the `llm` tests and the match-strength thresholds (A6) change.
- SRS 4.3 asks about Spring Boot. Constructor injection (section 3) works with or without it, so no test depends on the decision.
- Build tool: Maven with JDK 25 (decision 0001). The tag groups in section 2 are Surefire groups, selected with the profiles listed in README.md.
