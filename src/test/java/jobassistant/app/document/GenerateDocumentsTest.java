package jobassistant.app.document;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import jobassistant.app.document.GenerateDocuments.Step;
import jobassistant.app.matching.MatchEvidence;
import jobassistant.app.port.DraftWriter;
import jobassistant.app.port.DraftWriter.Reply;
import jobassistant.app.port.DraftWriter.Sentence;
import jobassistant.app.port.LlmUnavailableException;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.document.DocumentBody;
import jobassistant.domain.document.DocumentReview;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.profile.Employment;
import jobassistant.infra.index.InMemoryEvidenceIndex;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.HashEmbeddingModel;
import jobassistant.testfixtures.NoDraftWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("SRS-34")
@Tag("SRS-35")
@DisplayName("Generating documents")
class GenerateDocumentsTest {

    /** Answers every item with the given function, and records what it was asked. */
    private static final class Writer implements DraftWriter {
        final List<List<EvidenceItem>> bulletCalls = new ArrayList<>();
        final List<List<EvidenceItem>> letterCalls = new ArrayList<>();
        Function<EvidenceItem, String> bullet = EvidenceItem::text;
        Function<EvidenceItem, String> sentence = item -> "I have used " + item.text() + ".";
        int invalidLetters;
        Runnable onLetter = () -> { };

        @Override
        public Reply bullets(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt) {
            bulletCalls.add(items);
            return written(items, bullet);
        }

        @Override
        public Reply letter(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt) {
            letterCalls.add(items);
            assertThat(attempt).isEqualTo(letterCalls.size());
            onLetter.run();
            return letterCalls.size() <= invalidLetters ? new Reply.Invalid(List.of("not JSON"))
                    : written(items, sentence);
        }

        private static Reply written(List<EvidenceItem> items, Function<EvidenceItem, String> words) {
            return new Reply.Written(items.stream()
                    .map(item -> new Sentence(words.apply(item), Set.of(item.id()))).toList());
        }
    }

    private final VaultSession vault = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    private final ManageDocuments manage = new ManageDocuments(vault.transactions(), vault.documentVersions(),
            vault.jobs(), vault.evidence(), vault.profile(), Set.of("Java", "Docker", "Spring Boot"),
            Clock.fixed(Instant.parse("2026-12-29T00:00:00Z"), ZoneOffset.UTC));
    private final Writer writer = new Writer();
    private final EvidenceItem java = anEvidence().skill("Java").build();
    private final EvidenceItem api = anEvidence().project("REST API with Spring Boot").build();
    private final Job job = aJob().title("Backend Developer").company("Acme Corp").build().withRequirements(List.of(
            JobRequirement.required(RequirementCategory.TECHNOLOGY, "Java"),
            JobRequirement.required(RequirementCategory.QUALIFICATION, "AWS Certified Developer")),
            AnalysisState.ANALYZED);

    @BeforeEach
    void store() {
        vault.evidence().save(java);
        vault.evidence().save(api);
        vault.jobs().save(job);
    }

    private GenerationOutcome generate(DraftWriter with, JobId id) {
        return new GenerateDocuments(vault.transactions(), vault.jobs(), vault.settings(),
                new MatchEvidence(vault.transactions(), vault.evidence(),
                        new InMemoryEvidenceIndex(new HashEmbeddingModel())), manage, with).generate(id, steps::add);
    }

    private final List<Step> steps = new ArrayList<>();

    private GenerationOutcome.Generated generated() {
        return (GenerationOutcome.Generated) generate(writer, job.id());
    }

    private static List<String> claims(DocumentVersion version) {
        return version.body().claims().stream().map(placed -> placed.claim().text()).toList();
    }

    @Test
    @Tag("SRS-36")
    @Tag("SRS-44")
    @Tag("SRS-70")
    @DisplayName("both documents are saved with every claim linked to Verified evidence")
    void savesBoth() {
        vault.evidence().save(anEvidence().inferred().skill("Docker").build());

        GenerationOutcome.Generated outcome = generated();

        assertThat(steps).containsExactly(Step.CHOOSING_EVIDENCE, Step.WRITING_RESUME, Step.WRITING_LETTER);
        DocumentVersion letter = outcome.letter().orElseThrow();
        assertThat(manage.versions(job.id())).containsExactly(outcome.resume(), letter);
        assertThat(claims(outcome.resume())).containsExactly("REST API with Spring Boot", "Java");
        assertThat(letter.body().opening()).contains("Backend Developer at Acme Corp", "asks for Java.");
        assertThat(manage.review(outcome.resume()).isExportable()).isTrue();
        assertThat(manage.review(letter).isExportable()).isTrue();
        assertThat(claims(letter)).containsExactly("I have used Java.", "I have used REST API with Spring Boot.");
    }

    @Test
    @Tag("SRS-38")
    @Tag("SRS-39")
    @DisplayName("a proposal that says more than its evidence is not used: a bullet keeps its words, a sentence is left out")
    void inflated() {
        writer.bullet = item -> "Led a team of 12 engineers building a REST API with Spring Boot and Docker";
        writer.sentence = item -> item.equals(java) ? "I have 3 years of Java experience." : "I built a REST API.";

        GenerationOutcome.Generated outcome = generated();

        assertThat(claims(outcome.resume())).containsExactly("REST API with Spring Boot", "Java");
        assertThat(claims(outcome.letter().orElseThrow())).containsExactly("I built a REST API.");
        assertThat(outcome.rejectedBullets()).isEqualTo(3); // one bullet in each attempt
        assertThat(outcome.rejectedLetter()).isEqualTo(1);
    }

    @Test
    @Tag("SRS-38")
    @Tag("V2")
    @DisplayName("a certification the job requires and I lack is in neither document")
    void lackedCertification() {
        writer.sentence = item -> "I am an AWS Certified Developer and use " + item.text() + ".";
        writer.bullet = item -> "AWS Certified Developer: " + item.text();

        GenerationOutcome.Generated outcome = generated();

        assertThat(claims(outcome.resume())).noneMatch(text -> text.contains("AWS"));
        assertThat(outcome.letter()).isEmpty();
        assertThat(writer.letterCalls).hasSize(GenerateDocuments.MAX_ATTEMPTS);
    }

    @Test
    @DisplayName("a sentence based on two items, or on none the model was given, is not used")
    void links() {
        DraftWriter mixing = new DraftWriter() {
            @Override
            public Reply bullets(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt) {
                return new Reply.Written(List.of(new Sentence("REST API with Spring Boot and Java",
                        Set.of(java.id(), api.id()))));
            }

            @Override
            public Reply letter(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt) {
                return new Reply.Written(List.of(new Sentence("I have used Java.", Set.of())));
            }
        };

        var outcome = (GenerationOutcome.Generated) generate(mixing, job.id());

        assertThat(claims(outcome.resume())).containsExactly("REST API with Spring Boot", "Java");
        assertThat(outcome.letter()).isEmpty();
    }

    @Test
    @DisplayName("an unusable answer is asked for again")
    void retry() {
        writer.invalidLetters = 2;

        assertThat(generated().letter()).isPresent();
        assertThat(writer.letterCalls).hasSize(3);
    }

    @Test
    @Tag("SRS-37")
    @DisplayName("structured values are never given to the model, not even inside an evidence item")
    void structuredValuesAreNotSent() {
        Employment acme = Employment.between("Acme Corp", "Junior Developer", YearMonth.of(2025, 6),
                YearMonth.of(2026, 3));
        vault.profile().save(aProfile().employment(acme).build());
        EvidenceItem atAcme = anEvidence().experience("Built reports at Acme Corp").build();
        vault.evidence().save(atAcme);
        writer.bullet = item -> item.text() + ".";

        GenerationOutcome.Generated outcome = generated();

        assertThat(writer.bulletCalls).containsExactly(List.of(api));
        assertThat(writer.letterCalls.getFirst()).doesNotContain(atAcme);
        assertThat(outcome.resume().body().fields()).containsExactly(acme);
        assertThat(claims(outcome.resume())).contains("Built reports at Acme Corp", "REST API with Spring Boot.");
    }

    @Nested
    @DisplayName("Nothing is saved")
    class NothingSaved {

        @Test
        @Tag("SRS-3")
        @DisplayName("when the model is not available")
        void unavailable() {
            assertThat(generate(new NoDraftWriter(), job.id()))
                    .isEqualTo(new GenerationOutcome.LlmUnavailable("No model in this test"));
            assertThat(manage.versions(job.id())).isEmpty();
        }

        @Test
        @DisplayName("when the model stops answering after the resume")
        void unavailableLater() {
            writer.onLetter = () -> {
                throw new LlmUnavailableException("Stopped", null);
            };

            assertThat(generate(writer, job.id())).isEqualTo(new GenerationOutcome.LlmUnavailable("Stopped"));
            assertThat(manage.versions(job.id())).isEmpty();
        }

        @Test
        @DisplayName("without Verified evidence, requirements or the job, and the model is not asked")
        void nothingToDo() {
            Job unread = aJob().build();
            vault.jobs().save(unread);
            assertThat(generate(writer, unread.id())).isEqualTo(new GenerationOutcome.NotAnalyzed());
            assertThat(generate(writer, JobId.random())).isEqualTo(new GenerationOutcome.JobGone());
            vault.evidence().delete(java.id());
            vault.evidence().delete(api.id());
            vault.evidence().save(anEvidence().inferred().skill("Java").build());
            assertThat(generate(writer, job.id())).isEqualTo(new GenerationOutcome.NoEvidence());
            assertThat(writer.bulletCalls).isEmpty();
        }

        @Test
        @DisplayName("when the job is deleted meanwhile")
        void jobGone() {
            writer.onLetter = () -> vault.jobs().delete(job.id());

            assertThat(generate(writer, job.id())).isEqualTo(new GenerationOutcome.JobGone());
            assertThat(vault.documentVersions().findByJob(job.id())).isEmpty();
        }
    }

    @Nested
    @Tag("SRS-44")
    @DisplayName("Versions")
    class Versions {

        @Test
        @DisplayName("each save is a new version, and earlier ones stay as they were")
        void newVersion() {
            DocumentVersion first = generated().resume();
            DocumentBody edited = new DocumentBody(first.kind(), "", List.of(), first.body().claims().subList(0, 1), "");

            DocumentVersion second = manage.save(job.id(), edited).orElseThrow();

            assertThat(second.number()).isEqualTo(2);
            assertThat(second.id()).isNotEqualTo(first.id());
            assertThat(second.job()).isEqualTo(job.id());
            assertThat(manage.versions(job.id())).contains(first, second);
            assertThat(manage.save(JobId.random(), edited)).isEqualTo(Optional.empty());
        }

        @Test
        @Tag("SRS-39")
        @Tag("SRS-41")
        @DisplayName("a saved version is checked against the evidence and profile as they are now")
        void reviewedNow() {
            Employment acme = Employment.ongoing("Acme Corp", "Developer", YearMonth.of(2025, 6));
            vault.profile().save(aProfile().employment(acme).build());
            DocumentVersion resume = generated().resume();
            vault.evidence().delete(java.id());
            vault.profile().save(aProfile().build());

            DocumentReview review = manage.review(resume);

            assertThat(review.flagged()).hasSize(1);
            assertThat(review.missingFields()).containsExactly(acme);
            assertThat(review.isExportable()).isFalse();
        }
    }
}
