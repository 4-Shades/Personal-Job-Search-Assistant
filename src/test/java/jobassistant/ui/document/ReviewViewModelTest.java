package jobassistant.ui.document;

import static jobassistant.testfixtures.DocumentBuilder.aResume;
import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import jobassistant.app.document.ExportDocument;
import jobassistant.app.document.ManageDocuments;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.Section;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.Job;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.domain.profile.Employment;
import jobassistant.testfixtures.FakeVaults;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("SRS-40")
@Tag("SRS-41")
@DisplayName("Document review")
class ReviewViewModelTest {

    @TempDir
    Path folder;

    private final VaultSession vault = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    private final ManageDocuments manage = new ManageDocuments(vault.transactions(), vault.documentVersions(),
            vault.jobs(), vault.evidence(), vault.profile(), Set.of("Java", "Docker"), Clock.systemUTC());
    private final List<DocumentVersion> saved = new ArrayList<>();
    private final ReviewViewModel model = new ReviewViewModel(manage, new ExportDocument(manage, lines -> new byte[] {1}),
            saved::add, Runnable::run, Runnable::run);
    private final Job job = aJob().build();
    private final EvidenceItem api = anEvidence().project("Built a REST API").build();
    private final EvidenceItem docker = anEvidence().skill("Docker").build();
    private final Employment acme = Employment.ongoing("Acme Corp", "Developer", YearMonth.of(2025, 6));
    private DocumentVersion version;

    @BeforeEach
    void store() {
        vault.jobs().save(job);
        vault.evidence().save(api);
        vault.evidence().save(docker);
        vault.profile().save(aProfile().employment(acme).build());
        vault.profile().saveContact(new ContactDetails("Juan Dela Cruz", "", "", ""));
        version = manage.save(job.id(), aResume().field(acme).claim(Section.PROJECTS, "Built a REST API", api)
                .claim(Section.SKILLS, "Docker", docker).build()).orElseThrow();
        model.show(version, "Tester at Acme: \"QA\"");
    }

    private ReviewLine line(String text) {
        return model.lines().stream().filter(line -> line.text().equals(text)).findFirst().orElseThrow();
    }

    private void type(String claim, String text) {
        model.select(line(claim));
        model.claimText().set(text);
    }

    @Test
    @DisplayName("each claim stands beside its evidence, and copied values name the profile")
    void besideEvidence() {
        assertThat(model.lines()).extracting(ReviewLine::text, ReviewLine::evidence, ReviewLine::check).contains(
                org.assertj.core.api.Assertions.tuple("Acme Corp", "From your profile", ""),
                org.assertj.core.api.Assertions.tuple("Built a REST API", "Built a REST API (Entered by user, Verified)",
                        "Supported"));
        assertThat(model.canExport().get()).isTrue();
        assertThat(model.canEdit().get()).isFalse();
        assertThat(model.suggestedName()).isEqualTo("Resume - Tester at Acme QA.docx");
    }

    @Test
    @Tag("SRS-39")
    @DisplayName("a claim edited to say more is flagged and blocks export until it is removed")
    void flaggedThenRemoved() {
        type("Built a REST API", "Led a team of 12 engineers");
        assertThat(model.canExport().get()).isFalse();
        model.apply();

        assertThat(line("Led a team of 12 engineers").check()).startsWith("Not supported: ");
        assertThat(model.selected().get().text()).isEqualTo("Led a team of 12 engineers");
        assertThat(model.checkText().get()).startsWith("Not supported: 1 of 2 claims.");
        model.save();
        model.show(saved.getLast(), "");
        assertThat(model.canExport().get()).isFalse();

        model.select(line("Led a team of 12 engineers"));
        model.removeClaim();
        model.save();
        model.show(saved.getLast(), "");

        assertThat(model.lines()).noneMatch(line -> line.text().contains("Led a team"));
        assertThat(model.canExport().get()).isTrue();
    }

    @Test
    @Tag("SRS-39")
    @DisplayName("a claim is supported by linking other Verified evidence, and flagged again without it")
    void link() {
        type("Built a REST API", "Built a REST API with Docker");
        model.apply();
        assertThat(model.linkable()).extracting(EvidenceRow::id).containsExactly(docker.id());

        model.toLink().set(model.linkable().getFirst());
        model.link();
        assertThat(line("Built a REST API with Docker").check()).isEqualTo("Supported");

        model.selectedLink().set(model.linked().stream().filter(row -> row.id().equals(docker.id())).findFirst()
                .orElseThrow());
        model.unlink();
        assertThat(line("Built a REST API with Docker").check()).contains("Docker");
    }

    @Test
    @Tag("SRS-44")
    @DisplayName("saving makes version 2 and leaves version 1 as it was")
    void save() {
        type("Built a REST API", "Built one REST API");

        model.save();

        assertThat(saved).singleElement().satisfies(next -> assertThat(next.number()).isEqualTo(2));
        assertThat(manage.versions(job.id())).containsExactly(version, saved.getFirst());
        assertThat(model.message().get()).isEqualTo("Saved as version 2.");
        model.save();
        assertThat(saved).hasSize(1);
    }

    @Test
    @DisplayName("typed text is kept when another line or version is chosen, and saved when the vault is locked")
    void nothingLost() {
        type("Built a REST API", "Built one REST API");
        model.select(line("Docker"));
        assertThat(model.selected().get().text()).isEqualTo("Docker");
        assertThat(model.lines()).anyMatch(line -> line.text().equals("Built one REST API"));

        model.show(null, "");
        assertThat(model.lines()).isEmpty();
        assertThat(model.canExport().get()).isFalse();
        model.show(version, "");
        assertThat(model.unsaved().get()).isTrue();
        assertThat(model.lines()).anyMatch(line -> line.text().equals("Built one REST API"));

        model.saveAll();
        assertThat(manage.versions(job.id())).hasSize(2);
        model.saveAll();
        assertThat(manage.versions(job.id())).hasSize(2);
    }

    @Test
    @DisplayName("undoing a change by hand leaves nothing to save, and an empty claim is refused")
    void undone() {
        type("Built a REST API", "Built one REST API");
        model.apply();
        model.claimText().set("  ");
        model.apply();
        assertThat(model.message().get()).isEqualTo("A claim must not be blank. The claim keeps its earlier text.");
        assertThat(model.claimText().get()).isEqualTo("Built one REST API");

        model.claimText().set("Built a REST API");
        model.apply();

        assertThat(model.unsaved().get()).isFalse();
        assertThat(model.canExport().get()).isTrue();
    }

    @Test
    @Tag("SRS-37")
    @DisplayName("after the profile changed, its values can be taken over and the claims stay")
    void profileChanged() {
        Employment corrected = Employment.ongoing("Acme Corporation", "Developer", YearMonth.of(2025, 6));
        vault.profile().save(aProfile().employment(corrected).build());
        model.refresh();
        assertThat(model.canExport().get()).isFalse();
        assertThat(model.profileNewer().get()).isTrue();

        model.useCurrentProfile();
        model.save();
        model.show(saved.getFirst(), "");

        assertThat(model.lines()).extracting(ReviewLine::text).contains("Acme Corporation", "Built a REST API")
                .doesNotContain("Acme Corp");
        assertThat(model.canExport().get()).isTrue();
    }

    @Test
    @Tag("SRS-42")
    @DisplayName("the document is written to the chosen file, and a failure says what to do")
    void export() throws IOException {
        Path target = folder.resolve("resume.docx");
        model.export(target);
        assertThat(target).hasBinaryContent(new byte[] {1});
        assertThat(model.message().get()).isEqualTo("Exported to " + target + ".");

        model.export(folder.resolve("missing").resolve("resume.docx"));
        assertThat(model.message().get()).startsWith("The file could not be written.");

        vault.evidence().delete(api.id());
        model.export(target);
        assertThat(model.message().get()).startsWith("Not exported.").contains("Built a REST API");
        assertThat(Files.size(target)).isEqualTo(1);
    }

    @Test
    @DisplayName("a missing name is pointed out")
    void nameMissing() {
        vault.profile().saveContact(ContactDetails.none());
        model.refresh();

        assertThat(model.checkText().get()).endsWith("Your name is missing: enter it in the Profile tab.");
        assertThat(model.canExport().get()).isTrue();
    }
}
