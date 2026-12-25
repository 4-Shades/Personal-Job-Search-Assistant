package jobassistant.domain.profile;

/**
 * A structured profile field that only the user can change (SRS-12): an employment (employer,
 * title and dates), an education entry or a certification.
 */
public sealed interface StructuredField permits Employment, Education, Certification {

    /** Lower case, for messages, such as {@code employment}. */
    String kind();
}
