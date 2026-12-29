package jobassistant.infra.index;

import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import jobassistant.app.port.EvidenceIndex.Hit;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceStatus;
import jobassistant.testfixtures.HashEmbeddingModel;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Test list 6.7. */
@Tag("unit")
@Tag("SRS-11")
@DisplayName("Evidence index")
class InMemoryEvidenceIndexTest {

    private final HashEmbeddingModel model = new HashEmbeddingModel();
    private final InMemoryEvidenceIndex index = new InMemoryEvidenceIndex(model);
    private final EvidenceItem docker = anEvidence().skill("Docker").build();
    private final EvidenceItem cobol = anEvidence().skill("COBOL").build();

    private List<EvidenceItem> found(String query) {
        return index.search(query, EvidenceStatus.VERIFIED).stream()
                .filter(hit -> hit.similarity() > 0.5).map(Hit::item).toList();
    }

    @Test
    @DisplayName("an added item is retrievable, best match first")
    void added() {
        EvidenceItem compose = anEvidence().skill("Docker Compose").build();

        index.update(List.of(compose, cobol, docker));

        assertThat(index.size()).isEqualTo(3);
        assertThat(found("Docker")).containsExactly(docker, compose);
        assertThat(index.search("Docker", EvidenceStatus.VERIFIED).getFirst().similarity())
                .isCloseTo(1.0, within(1e-6));
    }

    @Test
    @DisplayName("an edited item is found by its new text only")
    void edited() {
        index.update(List.of(docker));
        EvidenceItem changed = docker.withText("Kubernetes", UserEditFixture.token());

        index.update(List.of(changed));

        assertThat(found("Kubernetes")).containsExactly(changed);
        assertThat(found("Docker")).isEmpty();
        assertThat(index.size()).isEqualTo(1);
    }

    @Test
    @DisplayName("a deleted item is not retrieved")
    void deletedItemIsNotRetrieved() {
        index.update(List.of(docker, cobol));

        index.update(List.of(docker));

        assertThat(found("COBOL")).isEmpty();
        assertThat(index.size()).isEqualTo(1);
    }

    @Test
    @Tag("SRS-27")
    @DisplayName("retrieval can be restricted to Verified items, and a confirmed item moves over")
    void byStatus() {
        EvidenceItem inferred = anEvidence().inferred().skill("Docker").build();
        index.update(List.of(inferred));
        assertThat(index.search("Docker", EvidenceStatus.VERIFIED)).isEmpty();
        assertThat(index.search("Docker", EvidenceStatus.INFERRED)).hasSize(1);

        EvidenceItem confirmed = inferred.confirm(UserEditFixture.token());
        index.update(List.of(confirmed));

        assertThat(found("Docker")).containsExactly(confirmed);
        assertThat(index.search("Docker", EvidenceStatus.INFERRED)).isEmpty();
    }

    @Test
    @DisplayName("only new and changed texts are embedded again")
    void embedsOnlyChanges() {
        index.update(List.of(docker, cobol));
        index.update(List.of(docker, cobol));
        index.update(List.of(docker, cobol.withText("Fortran", UserEditFixture.token())));

        assertThat(model.embedded()).containsExactly("Docker", "COBOL", "Fortran");
    }

    @Test
    @DisplayName("an empty index finds nothing")
    void empty() {
        assertThat(index.search("Docker", EvidenceStatus.VERIFIED)).isEmpty();
    }
}
