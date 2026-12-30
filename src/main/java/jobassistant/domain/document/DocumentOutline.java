package jobassistant.domain.document;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.StructuredField;

/** The lines of a document in reading order, the same wherever it is shown. */
public final class DocumentOutline {

    /** What a line is. */
    public enum LineKind {
        HEADING,
        /** A value copied from the profile, such as an employer or dates. */
        FIELD,
        CLAIM,
        /** A fixed sentence of a letter. */
        TEXT
    }

    /** @param claim the claim's id, on a claim's line only */
    public record Line(LineKind kind, String text, Optional<ClaimId> claim) {

        public Line {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(text, "text");
            Objects.requireNonNull(claim, "claim");
        }
    }

    private final List<Line> lines = new ArrayList<>();

    private DocumentOutline() {
    }

    public static List<Line> of(DocumentBody body) {
        DocumentOutline outline = new DocumentOutline();
        body.opening().lines().forEach(line -> outline.add(LineKind.TEXT, line));
        outline.claims(body, Section.LETTER);
        outline.section("Experience", body, Employment.class, Section.EXPERIENCE);
        outline.section("Projects", body, null, Section.PROJECTS);
        outline.section("Skills", body, null, Section.SKILLS);
        outline.section("Education", body, Education.class, null);
        outline.section("Certifications", body, Certification.class, null);
        body.closing().lines().forEach(line -> outline.add(LineKind.TEXT, line));
        return List.copyOf(outline.lines);
    }

    private void section(String heading, DocumentBody body, Class<? extends StructuredField> fields, Section claims) {
        int before = lines.size();
        if (fields != null) {
            body.fields().stream().filter(fields::isInstance).forEach(this::field);
        }
        if (claims != null) {
            claims(body, claims);
        }
        if (lines.size() > before) {
            lines.add(before, new Line(LineKind.HEADING, heading, Optional.empty()));
        }
    }

    private void field(StructuredField field) {
        switch (field) {
            case Employment job -> {
                add(LineKind.FIELD, job.employer());
                add(LineKind.FIELD, job.title());
                add(LineKind.FIELD, DateText.period(job.start(), job.end()));
            }
            case Education study -> {
                add(LineKind.FIELD, study.institution());
                add(LineKind.FIELD, study.qualification());
                add(LineKind.FIELD, DateText.period(study.start(), study.end()));
            }
            case Certification held -> {
                add(LineKind.FIELD, held.name());
                add(LineKind.FIELD, held.issuer());
                add(LineKind.FIELD, "Issued " + DateText.month(held.issued())
                        + held.expires().map(end -> ", expires " + DateText.month(end)).orElse(""));
            }
        }
    }

    private void claims(DocumentBody body, Section section) {
        body.claimsIn(section).forEach(claim ->
                lines.add(new Line(LineKind.CLAIM, claim.text(), Optional.of(claim.id()))));
    }

    private void add(LineKind kind, String text) {
        lines.add(new Line(kind, text, Optional.empty()));
    }
}
