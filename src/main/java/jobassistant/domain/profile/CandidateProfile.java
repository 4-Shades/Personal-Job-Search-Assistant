package jobassistant.domain.profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import jobassistant.domain.UserEdit;

/**
 * The candidate's structured fields: employers, titles and dates, education and certifications
 * (SRS-12). Every change needs a {@link UserEdit}, so only the user can make one. Imports offer
 * {@link ProfileSuggestion}s instead. Immutable: a change gives a new profile.
 */
public final class CandidateProfile {

    private static final CandidateProfile EMPTY = new CandidateProfile(List.of());

    private final List<StructuredField> fields;

    private CandidateProfile(List<StructuredField> fields) {
        this.fields = List.copyOf(fields);
    }

    public static CandidateProfile empty() {
        return EMPTY;
    }

    /**
     * Rebuilds a stored profile, keeping the field order and dropping repeats. For the
     * repositories only: {@code ArchitectureTest} allows calls from
     * {@code jobassistant.infra.persistence} alone.
     */
    public static CandidateProfile restore(List<? extends StructuredField> fields) {
        List<StructuredField> distinct = new ArrayList<>();
        for (StructuredField field : fields) {
            Objects.requireNonNull(field, "field");
            if (!distinct.contains(field)) {
                distinct.add(field);
            }
        }
        return new CandidateProfile(distinct);
    }

    /** Every field, in the order the user added them. */
    public List<StructuredField> fields() {
        return fields;
    }

    public List<Employment> employments() {
        return only(Employment.class);
    }

    public List<Education> education() {
        return only(Education.class);
    }

    public List<Certification> certifications() {
        return only(Certification.class);
    }

    public boolean contains(StructuredField field) {
        return fields.contains(field);
    }

    /** Adds the field, unless the profile already holds it. */
    public CandidateProfile add(StructuredField field, UserEdit edit) {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(edit, "edit");
        if (contains(field)) {
            return this;
        }
        List<StructuredField> changed = new ArrayList<>(fields);
        changed.add(field);
        return new CandidateProfile(changed);
    }

    /** Replaces a field with one of the same kind, keeping its place. */
    public CandidateProfile replace(StructuredField current, StructuredField replacement, UserEdit edit) {
        Objects.requireNonNull(current, "current");
        Objects.requireNonNull(replacement, "replacement");
        Objects.requireNonNull(edit, "edit");
        if (current.getClass() != replacement.getClass()) {
            throw new IllegalArgumentException(
                    withArticle(current.kind()) + " can only be replaced by another " + current.kind());
        }
        if (!contains(current)) {
            throw new IllegalArgumentException("The " + current.kind() + " to replace is not in the profile");
        }
        List<StructuredField> changed = new ArrayList<>();
        for (StructuredField field : fields) {
            StructuredField kept = field.equals(current) ? replacement : field;
            if (!changed.contains(kept)) {
                changed.add(kept);
            }
        }
        return new CandidateProfile(changed);
    }

    /** Removes the field. Removing a field the profile does not hold changes nothing. */
    public CandidateProfile remove(StructuredField field, UserEdit edit) {
        Objects.requireNonNull(field, "field");
        Objects.requireNonNull(edit, "edit");
        List<StructuredField> changed = new ArrayList<>(fields);
        changed.remove(field);
        return new CandidateProfile(changed);
    }

    /** The user accepts a field an import suggested. */
    public CandidateProfile accept(ProfileSuggestion suggestion, UserEdit edit) {
        Objects.requireNonNull(suggestion, "suggestion");
        return add(suggestion.field(), edit);
    }

    private <T extends StructuredField> List<T> only(Class<T> kind) {
        return fields.stream().filter(kind::isInstance).map(kind::cast).toList();
    }

    private static String withArticle(String kind) {
        String article = "aeiou".indexOf(kind.charAt(0)) >= 0 ? "An " : "A ";
        return article + kind;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CandidateProfile that && fields.equals(that.fields);
    }

    @Override
    public int hashCode() {
        return fields.hashCode();
    }

    @Override
    public String toString() {
        return "CandidateProfile[" + employments().size() + " employments, " + education().size()
                + " education entries, " + certifications().size() + " certifications]";
    }
}
