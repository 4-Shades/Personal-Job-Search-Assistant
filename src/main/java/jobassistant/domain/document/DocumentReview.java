package jobassistant.domain.document;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.profile.StructuredField;

/**
 * A document's structured fields and claims with the check of each claim. While any claim is
 * flagged the document cannot be exported (SRS-39). A claim is checked again only when its text,
 * its links or the facts behind it changed (SRS-41). Immutable: each change gives a new review.
 */
public final class DocumentReview {

    /** {@link ClaimValidator}, or a counting one in tests of this package. */
    @FunctionalInterface
    interface Checker {
        ClaimCheck check(Claim claim, ClaimFacts facts);
    }

    private final List<StructuredField> fields;
    private final List<ClaimCheck> checks;
    private final ClaimFacts facts;
    private final Checker checker;

    private DocumentReview(List<StructuredField> fields, List<ClaimCheck> checks, ClaimFacts facts, Checker checker) {
        this.fields = fields;
        this.checks = checks;
        this.facts = facts;
        this.checker = checker;
    }

    /**
     * Checks every claim of a new document.
     *
     * @param fields copied from the profile; one the profile does not hold is refused (SRS-37)
     */
    public static DocumentReview start(List<? extends StructuredField> fields, List<Claim> claims, ClaimFacts facts) {
        return start(fields, claims, facts, new ClaimValidator()::check);
    }

    static DocumentReview start(List<? extends StructuredField> fields, List<Claim> claims, ClaimFacts facts,
            Checker checker) {
        for (StructuredField field : fields) {
            if (!facts.profile().contains(field)) {
                throw new IllegalArgumentException("The " + field.kind() + " is not in the profile as written");
            }
        }
        Set<ClaimId> ids = new HashSet<>();
        if (!claims.stream().allMatch(claim -> ids.add(claim.id()))) {
            throw new IllegalArgumentException("Two claims have the same id");
        }
        return new DocumentReview(List.copyOf(fields), List.of(), facts, checker).with(claims, facts);
    }

    /**
     * Checks a saved document. The profile may have changed since: a field it no longer holds is
     * kept, but blocks export.
     */
    static DocumentReview reopen(List<? extends StructuredField> fields, List<Claim> claims, ClaimFacts facts) {
        return new DocumentReview(List.copyOf(fields), List.of(), facts, new ClaimValidator()::check).with(claims, facts);
    }

    /** The fields copied from the profile. They are never rewritten, so they are not claims. */
    public List<StructuredField> fields() {
        return fields;
    }

    public List<Claim> claims() {
        return checks.stream().map(ClaimCheck::claim).toList();
    }

    /** One check per claim, in document order. */
    public List<ClaimCheck> checks() {
        return checks;
    }

    public List<ClaimCheck> flagged() {
        return checks.stream().filter(check -> !check.isValid()).toList();
    }

    /** For display. Before writing a file, use {@link #requireExportable} with the facts as they are then. */
    public boolean isExportable() {
        return flagged().isEmpty() && missingFields().isEmpty();
    }

    /** Replaces the claim with the same id. */
    public DocumentReview edit(Claim changed, ClaimFacts current) {
        Objects.requireNonNull(changed, "changed");
        requireClaim(changed.id());
        return with(claims().stream().map(claim -> claim.id().equals(changed.id()) ? changed : claim).toList(),
                current);
    }

    public DocumentReview remove(ClaimId id) {
        requireClaim(id);
        return with(claims().stream().filter(claim -> !claim.id().equals(id)).toList(), facts);
    }

    /** After evidence or the profile changed: checks the claims this affects. */
    public DocumentReview recheck(ClaimFacts current) {
        return with(claims(), current);
    }

    /**
     * Refuses a document with an unsupported claim (SRS-39).
     *
     * @param current the facts now, so that evidence changed since the review counts
     * @throws UnsupportedClaimsException naming what is not supported
     */
    public void requireExportable(ClaimFacts current) {
        DocumentReview now = recheck(current);
        List<String> reasons = new ArrayList<>();
        for (ClaimCheck check : now.flagged()) {
            reasons.add("\"" + check.claim().text() + "\": " + check.problems().stream().map(ClaimProblem::message)
                    .collect(Collectors.joining("; ")));
        }
        for (StructuredField field : now.missingFields()) {
            reasons.add("The " + field.kind() + " is no longer in your profile as written");
        }
        if (!reasons.isEmpty()) {
            throw new UnsupportedClaimsException("Not exported. Remove or support these first:\n"
                    + String.join("\n", reasons));
        }
    }

    /** The stored items the claim links to. An item that was deleted is not among them. */
    public List<EvidenceItem> evidence(Claim claim) {
        return claim.evidence().stream().map(facts.evidence()::get).filter(Objects::nonNull)
                .sorted(Comparator.comparing(EvidenceItem::text)).toList();
    }

    /** Fields the profile no longer holds as written. */
    public List<StructuredField> missingFields() {
        return fields.stream().filter(field -> !facts.profile().contains(field)).toList();
    }

    private void requireClaim(ClaimId id) {
        if (claims().stream().noneMatch(claim -> claim.id().equals(id))) {
            throw new IllegalArgumentException("The document has no such claim");
        }
    }

    private DocumentReview with(List<Claim> claims, ClaimFacts current) {
        Map<Claim, ClaimCheck> known = new HashMap<>();
        checks.forEach(check -> known.put(check.claim(), check));
        List<ClaimCheck> updated = claims.stream().map(claim -> {
            ClaimCheck before = known.get(claim);
            return before != null && facts.relevantTo(claim).equals(current.relevantTo(claim)) ? before
                    : checker.check(claim, current);
        }).toList();
        return new DocumentReview(fields, updated, current, checker);
    }
}
