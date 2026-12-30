package jobassistant.domain.document;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.StructuredField;

/** The lines of a document in reading order, the same wherever it is shown. */
public final class DocumentOutline {

    /** What a line is. */
    public enum LineKind {
        /** The candidate's name, at the top. */
        NAME,
        /** Email, phone and location, in one line. */
        CONTACT,
        HEADING,
        /** The first value of an employment, education or certification. */
        ENTRY,
        /** Another value copied from the profile, such as a title or dates. */
        FIELD,
        /** A claim shown as a bullet. */
        CLAIM,
        /** A claim that is one skill of the list. */
        SKILL,
        /** A claim that is a sentence of a letter. */
        SENTENCE,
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

    /** @param contact as it is now: it is not part of the saved version */
    public static List<Line> of(DocumentBody body, ContactDetails contact) {
        DocumentOutline outline = new DocumentOutline();
        if (!contact.fullName().isEmpty()) {
            outline.add(LineKind.NAME, contact.fullName());
        }
        if (!contact.reach().isEmpty()) {
            outline.add(LineKind.CONTACT, String.join(" | ", contact.reach()));
        }
        body.opening().lines().forEach(line -> outline.add(LineKind.TEXT, line));
        outline.claims(body, Section.LETTER);
        outline.section("Experience", body, Employment.class, Section.EXPERIENCE);
        outline.section("Projects", body, null, Section.PROJECTS);
        outline.section("Skills", body, null, Section.SKILLS);
        outline.section("Education", body, Education.class, null);
        outline.section("Certifications", body, Certification.class, null);
        body.closing().lines().forEach(line -> outline.add(LineKind.TEXT, line));
        if (body.kind() == DocumentKind.COVER_LETTER && !contact.fullName().isEmpty()) {
            outline.add(LineKind.TEXT, "Sincerely,");
            outline.add(LineKind.TEXT, contact.fullName());
        }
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
                add(LineKind.ENTRY, job.employer());
                add(LineKind.FIELD, job.title());
                add(LineKind.FIELD, DateText.period(job.start(), job.end()));
            }
            case Education study -> {
                add(LineKind.ENTRY, study.institution());
                add(LineKind.FIELD, study.qualification());
                add(LineKind.FIELD, DateText.period(study.start(), study.end()));
            }
            case Certification held -> {
                add(LineKind.ENTRY, held.name());
                add(LineKind.FIELD, held.issuer());
                add(LineKind.FIELD, "Issued " + DateText.month(held.issued())
                        + held.expires().map(end -> ", expires " + DateText.month(end)).orElse(""));
            }
        }
    }

    private void claims(DocumentBody body, Section section) {
        LineKind kind = switch (section) {
            case EXPERIENCE, PROJECTS -> LineKind.CLAIM;
            case SKILLS -> LineKind.SKILL;
            case LETTER -> LineKind.SENTENCE;
        };
        body.claimsIn(section).forEach(claim ->
                lines.add(new Line(kind, claim.text(), Optional.of(claim.id()))));
    }

    private void add(LineKind kind, String text) {
        lines.add(new Line(kind, text, Optional.empty()));
    }
}
