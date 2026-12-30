package jobassistant.ui.document;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import jobassistant.domain.document.ClaimCheck;
import jobassistant.domain.document.ClaimId;
import jobassistant.domain.document.ClaimProblem;
import jobassistant.domain.document.DocumentOutline;
import jobassistant.domain.evidence.EvidenceItem;

/**
 * One line of a document beside its evidence (SRS-40).
 *
 * @param text     what the document says
 * @param evidence the linked evidence of a claim, or where another line comes from
 * @param check    "Supported" or the reasons a claim is not; empty for a line that is no claim
 */
public record ReviewLine(String text, String evidence, String check, Optional<ClaimId> claim) {

    static final String SUPPORTED = "Supported";

    public ReviewLine {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(evidence, "evidence");
        Objects.requireNonNull(check, "check");
        Objects.requireNonNull(claim, "claim");
    }

    static ReviewLine claim(DocumentOutline.Line line, ClaimCheck check, List<EvidenceItem> evidence) {
        return new ReviewLine(line.text(),
                evidence.stream().map(item -> EvidenceRow.of(item).label()).collect(Collectors.joining("\n")),
                check.isValid() ? SUPPORTED : "Not supported: " + check.problems().stream().map(ClaimProblem::message)
                        .collect(Collectors.joining("; ")), line.claim());
    }

    static ReviewLine other(DocumentOutline.Line line) {
        return new ReviewLine(line.text(), switch (line.kind()) {
            case NAME, CONTACT, ENTRY, FIELD -> "From your profile";
            default -> "";
        }, "", Optional.empty());
    }
}
