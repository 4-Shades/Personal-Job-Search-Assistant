package jobassistant.infra.llm;

import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import jobassistant.domain.job.WorkArrangement;

/**
 * The prompt and JSON schema for requirement extraction (SRS-21).
 *
 * <p>The job description is untrusted (SRS-25). It is placed only in the user
 * message, inside {@code <job_description>} tags, and any copy of those tags inside
 * the description is neutralized so the text cannot close the data block early.
 */
public final class ExtractionPrompt {

    /** The prompt version the application uses. Older versions stay for comparison. */
    public static final String VERSION = "v2";

    static final String OPEN_TAG = "<job_description>";
    static final String CLOSE_TAG = "</job_description>";

    private static final Pattern TAG_IN_TEXT = Pattern.compile("(?i)<\\s*(/?)\\s*job_description\\s*>");

    private final String version;
    private final String systemText;
    private final JsonSchema schema;

    private ExtractionPrompt(String version, String systemText) {
        this.version = version;
        this.systemText = systemText;
        this.schema = buildSchema();
    }

    /** Loads the current prompt version from the class path. */
    public static ExtractionPrompt load() {
        return load(VERSION);
    }

    /** Loads a given prompt version, such as "v0", from the class path. */
    public static ExtractionPrompt load(String version) {
        String resource = "/prompts/extract-requirements-" + version + ".txt";
        try (InputStream in = ExtractionPrompt.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalArgumentException("Unknown prompt version " + version + " (no " + resource + ")");
            }
            return new ExtractionPrompt(version, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read prompt resource " + resource, e);
        }
    }

    public String version() {
        return version;
    }

    /** The system message: instructions only, never job content. */
    public String system() {
        return systemText;
    }

    /** The user message: the description as delimited data. */
    public String user(String jobDescription) {
        Objects.requireNonNull(jobDescription, "jobDescription");
        return OPEN_TAG + "\n" + neutralizeTags(jobDescription.strip()) + "\n" + CLOSE_TAG;
    }

    /** The JSON schema the model must follow. */
    public JsonSchema schema() {
        return schema;
    }

    static String neutralizeTags(String text) {
        return TAG_IN_TEXT.matcher(text).replaceAll("[$1job_description]");
    }

    private static JsonSchema buildSchema() {
        List<String> arrangements = Arrays.stream(WorkArrangement.values()).map(Enum::name).toList();
        JsonObjectSchema root = JsonObjectSchema.builder()
                .addProperty("requiredSkills", stringList("Required capabilities, not tool names"))
                .addProperty("requiredTechnologies", stringList("Required languages, frameworks, platforms and tools"))
                .addProperty("preferredSkills", stringList("Optional capabilities"))
                .addProperty("preferredTechnologies", stringList("Optional languages, frameworks, platforms and tools"))
                .addProperty("requiredQualifications", stringList("Required degrees, certifications, licenses, portfolios"))
                .addProperty("preferredQualifications", stringList("Optional degrees, certifications, licenses"))
                .addIntegerProperty("minimumYearsExperience", "Smallest number of years stated, or -1 if none")
                .addEnumProperty("workArrangement", arrangements, "Stated work arrangement, or NOT_STATED")
                .addStringProperty("deadline", "Application deadline as YYYY-MM-DD, or NOT_STATED")
                .required("requiredSkills", "requiredTechnologies", "preferredSkills", "preferredTechnologies",
                        "requiredQualifications", "preferredQualifications", "minimumYearsExperience",
                        "workArrangement", "deadline")
                .additionalProperties(false)
                .build();
        return JsonSchema.builder().name("JobRequirements").rootElement(root).build();
    }

    private static JsonArraySchema stringList(String description) {
        return JsonArraySchema.builder()
                .description(description)
                .items(JsonStringSchema.builder().build())
                .build();
    }
}
