package jobassistant.app.document;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import jobassistant.app.matching.MatchEvidence;
import jobassistant.app.port.DraftWriter.Reply;
import jobassistant.app.port.DraftWriter.Sentence;
import jobassistant.app.port.DraftWriter;
import jobassistant.app.port.JobRepository;
import jobassistant.app.port.LlmUnavailableException;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.SettingsRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.document.Claim;
import jobassistant.domain.document.ClaimFacts;
import jobassistant.domain.document.ClaimId;
import jobassistant.domain.document.ClaimValidator;
import jobassistant.domain.document.CoverLetterAssembler;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.EvidenceSelection;
import jobassistant.domain.document.ResumeAssembler;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;

/**
 * Drafts a resume and a cover letter for a job from Verified evidence (SRS-34, SRS-35).
 *
 * <p>The job decides which evidence is used and in what order, without the model. The model only words
 * each chosen item, as a bullet or a letter sentence, and never sees the job's text.
 * {@link ClaimValidator} checks each proposal. A bullet that says more than its evidence goes back to
 * the evidence's own words; such a letter sentence is left out.
 *
 * <p>The model is called outside any transaction, because the calls can take minutes.
 */
public final class GenerateDocuments {

    /** What is being done, for progress (SRS-70). */
    public enum Step {
        CHOOSING_EVIDENCE,
        WRITING_RESUME,
        WRITING_LETTER
    }

    /** The first try and two retries, as for reading requirements (A3). */
    public static final int MAX_ATTEMPTS = 3;

    private record Inputs(Job job, OllamaEndpoint endpoint, ClaimFacts facts) {
    }

    private final Transactions transactions;
    private final JobRepository jobs;
    private final SettingsRepository settings;
    private final MatchEvidence matching;
    private final ManageDocuments documents;
    private final DraftWriter writer;
    private final ClaimValidator validator = new ClaimValidator();

    public GenerateDocuments(Transactions transactions, JobRepository jobs, SettingsRepository settings,
            MatchEvidence matching, ManageDocuments documents, DraftWriter writer) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.jobs = Objects.requireNonNull(jobs, "jobs");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.matching = Objects.requireNonNull(matching, "matching");
        this.documents = Objects.requireNonNull(documents, "documents");
        this.writer = Objects.requireNonNull(writer, "writer");
    }

    /** @param onStep told each step before it starts */
    public GenerationOutcome generate(JobId id, Consumer<Step> onStep) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(onStep, "onStep");
        Optional<Inputs> found = transactions.inTransaction(() -> jobs.findById(id).map(job ->
                new Inputs(job, settings.ollamaEndpoint(), documents.facts(Optional.of(job)))));
        if (found.isEmpty()) {
            return new GenerationOutcome.JobGone();
        }
        Inputs inputs = found.get();
        if (inputs.job().requirements().isEmpty()) {
            return new GenerationOutcome.NotAnalyzed();
        }
        onStep.accept(Step.CHOOSING_EVIDENCE);
        MatchEvidence.Found match = matching.matchAll(List.of(inputs.job()), inputs.facts().profile(),
                inputs.facts().today()).getFirst();
        // In the vault's order, so the same evidence always gives the same resume.
        EvidenceSelection selection = EvidenceSelection.forJob(match.requirements(), match.projects(),
                transactions.inTransaction(documents::evidence), inputs.facts().profile());
        if (selection.isEmpty()) {
            return new GenerationOutcome.NoEvidence();
        }
        try {
            onStep.accept(Step.WRITING_RESUME);
            Wording bullets = word(inputs, selection.bullets(), writer::bullets);
            onStep.accept(Step.WRITING_LETTER);
            Wording letter = word(inputs, selection.forLetter(), writer::letter);
            return save(id, match, selection, bullets, letter);
        } catch (LlmUnavailableException e) {
            return new GenerationOutcome.LlmUnavailable(e.getMessage());
        }
    }

    /** One of the writer's calls. */
    @FunctionalInterface
    private interface Call {
        Reply ask(OllamaEndpoint endpoint, List<EvidenceItem> items, int attempt);
    }

    /** Supported words for some of the items, in the items' order, and how many proposals were not supported. */
    private record Wording(Map<EvidenceId, String> texts, int rejected) {
    }

    /** Tries again only while nothing in the answer can be used. */
    private Wording word(Inputs inputs, List<EvidenceItem> chosen, Call call) {
        // Structured values are never given to the model to rewrite (SRS-37).
        List<EvidenceItem> items = chosen.stream()
                .filter(item -> !ResumeAssembler.namesField(item, inputs.facts().profile())).toList();
        int rejected = 0;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS && !items.isEmpty(); attempt++) {
            if (call.ask(inputs.endpoint(), items, attempt) instanceof Reply.Written written) {
                Map<EvidenceId, String> supported = new HashMap<>();
                for (Sentence sentence : written.sentences()) {
                    if (isSupported(sentence, inputs.facts())) {
                        supported.putIfAbsent(sentence.evidence().iterator().next(), sentence.text());
                    } else {
                        rejected++;
                    }
                }
                if (!supported.isEmpty()) {
                    Map<EvidenceId, String> ordered = new LinkedHashMap<>();
                    items.stream().map(EvidenceItem::id).filter(supported::containsKey)
                            .forEach(id -> ordered.put(id, supported.get(id)));
                    return new Wording(ordered, rejected);
                }
            }
        }
        return new Wording(Map.of(), rejected);
    }

    /** A sentence about two items could tie a result to the wrong one, so it must be based on exactly one. */
    private boolean isSupported(Sentence sentence, ClaimFacts facts) {
        return sentence.evidence().size() == 1
                && validator.check(claim(sentence.text(), sentence.evidence()), facts).isValid();
    }

    private static Claim claim(String text, Set<EvidenceId> evidence) {
        return new Claim(ClaimId.random(), text, evidence);
    }

    /** Both documents or neither, with the job and profile as they are now. */
    private GenerationOutcome save(JobId id, MatchEvidence.Found match, EvidenceSelection selection, Wording bullets,
            Wording letter) {
        return transactions.inTransaction(() -> {
            Optional<Job> job = jobs.findById(id);
            if (job.isEmpty()) {
                return new GenerationOutcome.JobGone();
            }
            ClaimFacts now = documents.facts(job);
            DocumentVersion resume = documents.save(id, ResumeAssembler.assemble(now.profile(), selection,
                    bullets.texts(), now.today())).orElseThrow();
            List<Claim> sentences = letter.texts().entrySet().stream()
                    .map(entry -> claim(entry.getValue(), Set.of(entry.getKey()))).toList();
            Optional<DocumentVersion> saved = sentences.isEmpty() ? Optional.empty()
                    : documents.save(id, CoverLetterAssembler.assemble(job.get(), match.requirements(), sentences));
            return new GenerationOutcome.Generated(resume, saved, bullets.rejected(), letter.rejected());
        });
    }
}
