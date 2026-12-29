package jobassistant.infra.llm;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import jobassistant.domain.job.WorkArrangement;

/**
 * Job requirements exactly as the LLM returns them (SRS-21), validated with Bean
 * Validation before use (SRS-23).
 *
 * <p>This is the wire format between the model and the application. Sentinels mark
 * values the job does not state (SRS-22): {@code -1} for years and
 * {@link #NOT_STATED} for the deadline. Use {@link #minimumYears()} and
 * {@link #deadlineDate()} rather than reading the sentinels. {@link jobassistant.domain.job.JobAnalysis}
 * is the domain type.
 */
public record ExtractedJobRequirements(
        @NotNull @Size(max = MAX_ITEMS) List<@NotBlank @Size(max = MAX_ITEM_LENGTH) String> requiredSkills,
        @NotNull @Size(max = MAX_ITEMS) List<@NotBlank @Size(max = MAX_ITEM_LENGTH) String> requiredTechnologies,
        @NotNull @Size(max = MAX_ITEMS) List<@NotBlank @Size(max = MAX_ITEM_LENGTH) String> preferredSkills,
        @NotNull @Size(max = MAX_ITEMS) List<@NotBlank @Size(max = MAX_ITEM_LENGTH) String> preferredTechnologies,
        @NotNull @Size(max = MAX_ITEMS) List<@NotBlank @Size(max = MAX_ITEM_LENGTH) String> requiredQualifications,
        @NotNull @Size(max = MAX_ITEMS) List<@NotBlank @Size(max = MAX_ITEM_LENGTH) String> preferredQualifications,
        @NotNull @Min(NOT_STATED_YEARS) @Max(MAX_YEARS) Integer minimumYearsExperience,
        @NotNull WorkArrangement workArrangement,
        @NotNull @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}|" + NOT_STATED) String deadline) {

    /** Marks a text value the job description does not state. */
    public static final String NOT_STATED = "NOT_STATED";

    /** Marks a number of years the job description does not state. */
    public static final int NOT_STATED_YEARS = -1;

    static final int MAX_ITEMS = 40;
    static final int MAX_ITEM_LENGTH = 120;
    static final int MAX_YEARS = 40;

    /** The minimum years of experience, or empty if not stated. */
    public OptionalInt minimumYears() {
        return minimumYearsExperience == null || minimumYearsExperience == NOT_STATED_YEARS
                ? OptionalInt.empty()
                : OptionalInt.of(minimumYearsExperience);
    }

    /** The application deadline, or empty if not stated. */
    public Optional<LocalDate> deadlineDate() {
        if (deadline == null || NOT_STATED.equals(deadline)) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDate.parse(deadline));
        } catch (DateTimeParseException notADate) {
            return Optional.empty();
        }
    }

    /**
     * Rejects a deadline that has the right shape but is not a real date, such as
     * 2027-02-30, so it counts as invalid output rather than "not stated".
     */
    @AssertTrue(message = "deadline must be a real calendar date or NOT_STATED")
    public boolean isDeadlineValid() {
        return deadline == null || NOT_STATED.equals(deadline) || deadlineDate().isPresent();
    }
}
