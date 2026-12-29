package jobassistant.app.knowledge;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.domain.evidence.EvidenceType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Filtering the knowledge base view (SRS-1, SRS-9). */
@Tag("unit")
@Tag("SRS-1")
@DisplayName("Evidence filter")
class EvidenceFilterTest {

    private final EvidenceItem springFromResume = anEvidence().skill("Spring Boot").fromDocument("resume.pdf").inferred().build();
    private final EvidenceItem typedProject = anEvidence().project("Inventory REST API").verified().build();

    @Test
    @DisplayName("the empty filter matches everything")
    void allMatches() {
        assertThat(EvidenceFilter.all().matches(springFromResume)).isTrue();
        assertThat(EvidenceFilter.all().matches(typedProject)).isTrue();
    }

    @Test
    @DisplayName("filters by type")
    void byType() {
        EvidenceFilter skills = new EvidenceFilter(Optional.of(EvidenceType.SKILL), Optional.empty(), "");

        assertThat(skills.matches(springFromResume)).isTrue();
        assertThat(skills.matches(typedProject)).isFalse();
    }

    @Test
    @DisplayName("filters by status")
    void byStatus() {
        EvidenceFilter inferred = new EvidenceFilter(Optional.empty(), Optional.of(EvidenceStatus.INFERRED), "");

        assertThat(inferred.matches(springFromResume)).isTrue();
        assertThat(inferred.matches(typedProject)).isFalse();
    }

    @Test
    @DisplayName("searches text and source, ignoring case and surrounding spaces")
    void byText() {
        assertThat(new EvidenceFilter(Optional.empty(), Optional.empty(), " spring ").matches(springFromResume))
                .isTrue();
        assertThat(new EvidenceFilter(Optional.empty(), Optional.empty(), "RESUME").matches(springFromResume))
                .isTrue();
        assertThat(new EvidenceFilter(Optional.empty(), Optional.empty(), "spring").matches(typedProject))
                .isFalse();
    }
}
