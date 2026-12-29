package jobassistant.infra.index;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import jobassistant.app.matching.MatchEvidence;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.match.MatchStrength;
import jobassistant.domain.match.RequirementMatch;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryEvidenceRepository;
import jobassistant.testfixtures.JobBuilder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Match strength with the real embedding model (assumption A6, open item O3 of decision 0002): on
 * the labeled sentences of phase 3, and on one-word skills like those an imported skills list gives.
 */
@Tag("integration")
@Tag("SRS-31")
@Tag("SRS-38")
@DisplayName("Match strength with the real model")
class MatchStrengthIT {

    private static final Set<String> TECHNOLOGIES = Set.of("Spring Boot", "Java", "Kotlin", "PostgreSQL", "Git",
            "React", "TypeScript", "Docker", "Kubernetes", "Power BI", "pandas", "TensorFlow", "Linux",
            "Salesforce Apex", "Terraform", "SAP ABAP", "Figma", "C# and .NET", "Splunk", "Golang", "Laravel");
    private static final Set<String> QUALIFICATIONS = Set.of("Bachelor's degree in Computer Science",
            "Oracle Java certification", "AWS Certified Solutions Architect", "CCNA certification");

    private final InMemoryEvidenceRepository store = new InMemoryEvidenceRepository();
    private final MatchEvidence matching = new MatchEvidence(new ImmediateTransactions(), store,
            new InMemoryEvidenceIndex(new BgeEmbeddingModel()));

    private List<RequirementMatch> match(RequirementCategory category, String... texts) {
        return matching.matchAll(List.of(JobBuilder.aJob().requirements(Arrays.stream(texts)
                .map(text -> JobRequirement.required(category, text)).toList()).build()),
                CandidateProfile.empty(), YearMonth.of(2027, 1)).getFirst().requirements();
    }

    private static List<String> notMissing(List<RequirementMatch> matches) {
        return matches.stream().filter(match -> match.strength() != MatchStrength.MISSING)
                .map(match -> match.requirement().text() + " " + match.strength() + " from "
                        + match.evidence().getFirst().item().text()).toList();
    }

    @Test
    @DisplayName("on the labeled sample, no requirement is overstated, and most Strong ones are found")
    void labeledSample() throws Exception {
        JsonNode sample;
        try (InputStream in = getClass().getResourceAsStream("/evidence/retrieval-sample.json")) {
            sample = new ObjectMapper().readTree(in);
        }
        for (JsonNode item : sample.path("evidence")) {
            store.save(anEvidence().of(EvidenceType.valueOf(item.path("type").asText()), item.path("text").asText())
                    .build());
        }
        List<String> overstated = new ArrayList<>();
        List<String> understated = new ArrayList<>();
        int correct = 0;
        for (JsonNode wanted : sample.path("requirements")) {
            String text = wanted.path("text").asText();
            MatchStrength expected = !wanted.path("strong").isEmpty() ? MatchStrength.STRONG
                    : !wanted.path("partial").isEmpty() ? MatchStrength.PARTIAL : MatchStrength.MISSING;
            RequirementCategory category = TECHNOLOGIES.contains(text) ? RequirementCategory.TECHNOLOGY
                    : QUALIFICATIONS.contains(text) ? RequirementCategory.QUALIFICATION : RequirementCategory.SKILL;
            MatchStrength actual = match(category, text).getFirst().strength();
            String line = text + ": expected " + expected + ", was " + actual;
            if (actual == expected) {
                correct++;
            } else if (actual.compareTo(expected) < 0) {
                overstated.add(line);
            } else {
                understated.add(line);
            }
        }
        System.out.println("Correct: " + correct + " of 39. Understated: " + understated);

        assertThat(overstated).isEmpty();
        assertThat(correct).isGreaterThanOrEqualTo(30);
    }

    @Test
    @Tag("V2")
    @DisplayName("one-word skills do not support unrelated technologies, skills or qualifications")
    void oneWordEvidence() {
        for (String skill : List.of("Java", "Spring Boot", "PostgreSQL", "MySQL", "React", "Tailwind CSS", "Docker",
                "Python", "pandas", "Git", "Linux", "Bash", "JUnit", "Agile Scrum", "HTML")) {
            store.save(anEvidence().skill(skill).build());
        }
        store.save(anEvidence().certification("Oracle Certified Associate, Java SE 8 Programmer").build());
        store.save(anEvidence().education("BS Information Technology").build());

        assertThat(notMissing(match(RequirementCategory.TECHNOLOGY, "COBOL", "Salesforce Apex", "Terraform", "SAP ABAP",
                "Figma", "Splunk", "Golang", "Laravel", "Kotlin", "Swift", "Photoshop", "Kafka", "Ruby on Rails",
                "MongoDB", "Angular", "Azure", "JavaScript", "Oracle Database", "Perl", "Unity"))).isEmpty();
        assertThat(notMissing(match(RequirementCategory.SKILL, "accounting", "customer service", "welding",
                "patient care", "contract negotiation", "event planning"))).isEmpty();
        assertThat(notMissing(match(RequirementCategory.QUALIFICATION, "AWS Certified Developer",
                "CCNA certification", "PMP certification", "driver's license", "Licensed Professional Teacher",
                "Registered Nurse", "Certified Public Accountant"))).isEmpty();

        assertThat(match(RequirementCategory.TECHNOLOGY, "Java", "Spring Boot", "Docker"))
                .allSatisfy(match -> assertThat(match.strength()).isEqualTo(MatchStrength.STRONG));
        assertThat(match(RequirementCategory.TECHNOLOGY, "Java 17", "Postgres"))
                .allSatisfy(match -> assertThat(match.strength()).isEqualTo(MatchStrength.PARTIAL));
    }

    @Test
    @DisplayName("Scenario: each requirement shows its evidence and match strength")
    void restApi() {
        store.save(anEvidence().project("Built a REST API for inventory tracking").build());

        RequirementMatch match = match(RequirementCategory.SKILL, "REST API design").getFirst();

        assertThat(match.evidence()).extracting(found -> found.item().text())
                .containsExactly("Built a REST API for inventory tracking");
        assertThat(match.strength()).isNotEqualTo(MatchStrength.MISSING);
    }
}
