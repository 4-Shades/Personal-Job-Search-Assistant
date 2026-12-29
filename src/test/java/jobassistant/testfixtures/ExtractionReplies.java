package jobassistant.testfixtures;

/** Model replies and the job description they belong to, for the scenarios of BDD.md section 6. */
public final class ExtractionReplies {

    /** The description of "Extraction produces typed records". */
    public static final String DESCRIPTION = """
            Java Developer
            Work setup: Hybrid.
            Requirements:
            - Java 17 and Spring Boot
            - REST API design
            - 2+ years of experience
            - BS Computer Science
            Preferred: Kubernetes
            Apply by 2027-01-31
            """;

    /** The right answer for {@link #DESCRIPTION}. */
    public static final String VALID = json("\"REST API design\"", "\"Java 17\", \"Spring Boot\"", "\"Kubernetes\"",
            "\"BS Computer Science\"", "2", "HYBRID", "2027-01-31");

    /** Prose, as a model that ignores the schema might answer. */
    public static final String PROSE = "Sure! This job needs Java and Spring Boot.";

    /** Follows the JSON shape but fails Bean Validation. */
    public static final String NEGATIVE_YEARS = json("", "\"Java 17\"", "", "", "-5", "HYBRID", "2027-01-31");

    private ExtractionReplies() {
    }

    /** Lists are given as the inside of a JSON array, such as {@code "\"Java\", \"SQL\""}. */
    public static String json(String requiredSkills, String requiredTechnologies, String preferredTechnologies,
            String requiredQualifications, String years, String arrangement, String deadline) {
        return """
                {"requiredSkills": [%s], "requiredTechnologies": [%s], "preferredSkills": [],
                 "preferredTechnologies": [%s], "requiredQualifications": [%s], "preferredQualifications": [],
                 "minimumYearsExperience": %s, "workArrangement": "%s", "deadline": "%s"}
                """.formatted(requiredSkills, requiredTechnologies, preferredTechnologies, requiredQualifications,
                years, arrangement, deadline);
    }
}
