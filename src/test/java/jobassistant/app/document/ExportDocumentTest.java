package jobassistant.app.document;

import static jobassistant.testfixtures.DocumentBuilder.aResume;
import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static jobassistant.testfixtures.JobBuilder.aJob;
import static jobassistant.testfixtures.ProfileBuilder.aProfile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.YearMonth;
import java.util.Set;
import java.util.stream.Collectors;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.document.DocumentOutline;
import jobassistant.domain.document.DocumentVersion;
import jobassistant.domain.document.Section;
import jobassistant.domain.document.UnsupportedClaimsException;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.job.Job;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.domain.profile.Employment;
import jobassistant.testfixtures.FakeVaults;
import jobassistant.testfixtures.UserEditFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("SRS-39")
@Tag("SRS-42")
@DisplayName("Exporting a document")
class ExportDocumentTest {

    @TempDir
    Path folder;

    private final VaultSession vault = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    private final ManageDocuments manage = new ManageDocuments(vault.transactions(), vault.documentVersions(),
            vault.jobs(), vault.evidence(), vault.profile(), Set.of(), Clock.systemUTC());
    private final ExportDocument export = new ExportDocument(manage, lines -> lines.stream()
            .map(DocumentOutline.Line::text).collect(Collectors.joining("\n")).getBytes(StandardCharsets.UTF_8));
    private final Job job = aJob().build();
    private final EvidenceItem java = anEvidence().inferred().skill("Java").build();
    private final Employment acme = Employment.ongoing("Acme Corp", "Developer", YearMonth.of(2025, 6));
    private DocumentVersion version;
    private Path target;

    @BeforeEach
    void store() {
        vault.jobs().save(job);
        vault.evidence().save(java);
        vault.profile().save(aProfile().employment(acme).build());
        vault.profile().saveContact(new ContactDetails("Juan Dela Cruz", "", "", ""));
        version = manage.save(job.id(), aResume().field(acme).claim(Section.SKILLS, "Java", java).build()).orElseThrow();
        target = folder.resolve("resume.docx");
    }

    @Test
    @Tag("SRS-10")
    @DisplayName("export is refused while a claim relies on an unconfirmed item, and allowed once it is confirmed")
    void refusedUntilConfirmed() throws IOException {
        assertThatThrownBy(() -> export.export(version, target)).isInstanceOf(UnsupportedClaimsException.class)
                .hasMessageContaining("Java");
        assertThat(folder).isEmptyDirectory();

        vault.evidence().save(java.confirm(UserEditFixture.token()));
        export.export(version, target);

        assertThat(target).hasContent("Juan Dela Cruz\nExperience\nAcme Corp\nDeveloper\nJun 2025 – Present\nSkills\nJava");
    }

    @Test
    @Tag("SRS-37")
    @DisplayName("export is refused when the profile no longer holds a field as written")
    void fieldGone() {
        vault.evidence().save(java.confirm(UserEditFixture.token()));
        vault.profile().save(aProfile().build());

        assertThatThrownBy(() -> export.export(version, target)).isInstanceOf(UnsupportedClaimsException.class);
        assertThat(target).doesNotExist();
    }

    @Test
    @DisplayName("a file that cannot be written leaves nothing behind")
    void notWritable() throws IOException {
        vault.evidence().save(java.confirm(UserEditFixture.token()));
        Files.createDirectories(target.resolve("not empty"));

        assertThatThrownBy(() -> export.export(version, target)).isInstanceOf(UncheckedIOException.class);
        assertThatThrownBy(() -> export.export(version, folder.resolve("missing").resolve("a.docx")))
                .isInstanceOf(UncheckedIOException.class);
        try (var files = Files.list(folder)) {
            assertThat(files).containsExactly(target);
        }
    }
}
