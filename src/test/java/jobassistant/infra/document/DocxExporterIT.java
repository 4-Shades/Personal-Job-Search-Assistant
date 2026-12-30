package jobassistant.infra.document;

import static jobassistant.testfixtures.DocumentBuilder.aLetter;
import static jobassistant.testfixtures.DocumentBuilder.aResume;
import static jobassistant.testfixtures.EvidenceBuilder.anEvidence;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.List;
import java.util.zip.ZipInputStream;
import jobassistant.domain.document.DocumentBody;
import jobassistant.domain.document.DocumentOutline;
import jobassistant.domain.document.DocumentOutline.Line;
import jobassistant.domain.document.DocumentOutline.LineKind;
import jobassistant.domain.document.Section;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("integration")
@Tag("SRS-42")
@Tag("V1")
@DisplayName("DOCX export")
class DocxExporterIT {

    private static final ContactDetails CONTACT =
            new ContactDetails("Juan Dela Cruz", "juan@example.com", "0900 000 0000", "Peñafrancia, Manila");

    private final EvidenceItem item = anEvidence().skill("Java").build();

    private static List<XWPFParagraph> read(List<Line> lines) throws IOException {
        try (var document = new XWPFDocument(new ByteArrayInputStream(new DocxExporter().export(lines)))) {
            return document.getParagraphs();
        }
    }

    private static List<String> texts(List<XWPFParagraph> paragraphs) {
        return paragraphs.stream().map(XWPFParagraph::getText).toList();
    }

    @Test
    @Tag("SRS-37")
    @DisplayName("every claim and structured field of the review screen is in the file, in the same order")
    void roundTripsEveryClaim() throws IOException {
        DocumentBody body = aResume()
                .field(Employment.between("Acme Corp", "Junior Developer", YearMonth.of(2025, 6), YearMonth.of(2026, 3)))
                .field(Education.ongoing("Example University", "BS Computer Science", YearMonth.of(2023, 8)))
                .field(Certification.of("Example Certified <Developer> & Co", "Example Institute", YearMonth.of(2025, 1)))
                .claim(Section.EXPERIENCE, "Fixed 40 reported bugs", item)
                .claim(Section.PROJECTS, "Built \"Inventory\" – a REST API", item)
                .claim(Section.SKILLS, "Java", item).claim(Section.SKILLS, "C++", item).build();

        List<XWPFParagraph> paragraphs = read(DocumentOutline.of(body, CONTACT));

        assertThat(texts(paragraphs)).containsExactly("Juan Dela Cruz",
                "juan@example.com | 0900 000 0000 | Peñafrancia, Manila",
                "Experience", "Acme Corp", "Junior Developer", "Jun 2025 – Mar 2026", "Fixed 40 reported bugs",
                "Projects", "Built \"Inventory\" – a REST API", "Skills", "Java, C++",
                "Education", "Example University", "BS Computer Science", "Aug 2023 – Present",
                "Certifications", "Example Certified <Developer> & Co", "Example Institute", "Issued Jan 2025");
        assertThat(paragraphs).filteredOn(paragraph -> paragraph.getNumID() != null).extracting(XWPFParagraph::getText)
                .containsExactly("Fixed 40 reported bugs", "Built \"Inventory\" – a REST API");
    }

    @Test
    @DisplayName("a letter's sentences form one paragraph")
    void letter() throws IOException {
        DocumentBody body = aLetter().claim(Section.LETTER, "I use Java.", item)
                .claim(Section.LETTER, "I fixed 40 bugs.", item).build();

        assertThat(texts(read(DocumentOutline.of(body, CONTACT)))).containsExactly("Juan Dela Cruz",
                "juan@example.com | 0900 000 0000 | Peñafrancia, Manila", "Dear Hiring Manager,",
                "I am applying for the position of Tester.", "I use Java. I fixed 40 bugs.", "Thank you.",
                "Sincerely,", "Juan Dela Cruz");
    }

    @Test
    @DisplayName("control characters do not damage the file, and it names no program or evidence")
    void cleanFile() throws IOException {
        Line claim = new Line(LineKind.CLAIM, "Built\u0002 an\u000B app", java.util.Optional.empty());

        assertThat(texts(read(List.of(claim)))).containsExactly("Built  an  app");
        try (var zip = new ZipInputStream(new ByteArrayInputStream(new DocxExporter().export(List.of(claim))))) {
            while (zip.getNextEntry() != null) {
                assertThat(new String(zip.readAllBytes(), StandardCharsets.UTF_8)).doesNotContain("Apache POI</dc:creator>");
            }
        }
    }
}
