package jobassistant.testfixtures;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import jobassistant.domain.document.Claim;
import jobassistant.domain.document.ClaimId;
import jobassistant.domain.document.DocumentBody;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.document.Section;
import jobassistant.domain.document.SectionClaim;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.profile.StructuredField;

/** {@code aResume().field(acme).claim(Section.PROJECTS, "Built an API", api).build()}. */
public final class DocumentBuilder {

    private final DocumentKind kind;
    private final List<StructuredField> fields = new ArrayList<>();
    private final List<SectionClaim> claims = new ArrayList<>();

    private DocumentBuilder(DocumentKind kind) {
        this.kind = kind;
    }

    public static DocumentBuilder aResume() {
        return new DocumentBuilder(DocumentKind.RESUME);
    }

    public static DocumentBuilder aLetter() {
        return new DocumentBuilder(DocumentKind.COVER_LETTER);
    }

    public DocumentBuilder field(StructuredField field) {
        fields.add(field);
        return this;
    }

    public DocumentBuilder claim(Section section, String text, EvidenceItem... evidence) {
        claims.add(new SectionClaim(section, new Claim(ClaimId.random(), text,
                Set.of(evidence).stream().map(EvidenceItem::id).collect(Collectors.toSet()))));
        return this;
    }

    public DocumentBody build() {
        boolean letter = kind == DocumentKind.COVER_LETTER;
        return new DocumentBody(kind, letter ? "Dear Hiring Manager,\nI am applying for the position of Tester." : "",
                fields, claims, letter ? "Thank you." : "");
    }
}
