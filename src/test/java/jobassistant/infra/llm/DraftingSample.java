package jobassistant.infra.llm;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import jobassistant.app.document.GenerateDocuments;
import jobassistant.app.document.ManageDocuments;
import jobassistant.app.matching.MatchEvidence;
import jobassistant.app.port.DraftWriter;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.job.AnalysisState;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.infra.index.BgeEmbeddingModel;
import jobassistant.infra.index.InMemoryEvidenceIndex;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.labeled.LabeledJob;

/** A fictional candidate and the labeled jobs, for generating documents with the real model. */
final class DraftingSample {

    final VaultSession vault = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    final ManageDocuments documents = new ManageDocuments(vault.transactions(), vault.documentVersions(), vault.jobs(),
            vault.evidence(), vault.profile(), TechnologyDictionary.knownNames(),
            Clock.fixed(Instant.parse("2026-12-29T00:00:00Z"), ZoneOffset.UTC));
    final GenerateDocuments generate;

    DraftingSample(DraftWriter writer) {
        OllamaSettings settings = OllamaSettings.fromSystemProperties();
        vault.settings().saveOllamaEndpoint(OllamaEndpoint.parse(settings.baseUrl(), settings.modelName()));
        evidence().forEach(vault.evidence()::save);
        vault.profile().save(aProfile()
                .employment(Employment.between("Acme Corp", "Junior Developer", YearMonth.of(2025, 6),
                        YearMonth.of(2026, 3)))
                .education(Education.between("Example State University", "BS Information Technology",
                        YearMonth.of(2021, 8), YearMonth.of(2025, 6)))
                .build());
        generate = new GenerateDocuments(vault.transactions(), vault.jobs(), vault.settings(),
                new MatchEvidence(vault.transactions(), vault.evidence(),
                        new InMemoryEvidenceIndex(new BgeEmbeddingModel())), documents, writer);
    }

    /** An analyzed job with the labeled requirements, saved in the vault. */
    Job save(LabeledJob labeled) {
        String title = labeled.description().lines().findFirst().orElseThrow().split(" [-(]")[0].strip();
        List<JobRequirement> requirements = new ArrayList<>();
        add(requirements, labeled.labels().requiredSkills(), RequirementCategory.SKILL);
        add(requirements, labeled.labels().requiredTechnologies(), RequirementCategory.TECHNOLOGY);
        add(requirements, labeled.labels().requiredQualifications(), RequirementCategory.QUALIFICATION);
        Job job = aJob().title(title).company("Example Co")
                .description(labeled.description()).build()
                .withRequirements(requirements, AnalysisState.ANALYZED);
        vault.jobs().save(job);
        return job;
    }

    private static void add(List<JobRequirement> all, List<String> labels, RequirementCategory category) {
        labels.forEach(label -> all.add(JobRequirement.required(category, label.split("\\|")[0])));
    }

    /** The items of the retrieval sample, and bullets as an imported resume has them. */
    private static List<EvidenceItem> evidence() {
        List<EvidenceItem> items = new ArrayList<>();
        try (InputStream in = DraftingSample.class.getResourceAsStream("/evidence/retrieval-sample.json")) {
            for (JsonNode item : new ObjectMapper().readTree(in).path("evidence")) {
                items.add(anEvidence().of(EvidenceType.valueOf(item.path("type").asText()), item.path("text").asText())
                        .build());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String bullet : List.of(
                "Fixed 40 reported bugs in the billing module",
                "Wrote 25 integration tests for the order service",
                "Moved nightly reports from Excel to a scheduled Python job",
                "Answered questions from two client teams about the public API")) {
            items.add(anEvidence().experience(bullet).build());
        }
        return items;
    }
}
