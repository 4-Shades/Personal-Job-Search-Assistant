package jobassistant.domain.job;

import java.util.Objects;

/** One requirement of a job, required or preferred (SRS-21). */
public record JobRequirement(RequirementCategory category, boolean required, String text) {

    public static final int MAX_LENGTH = 500;

    public JobRequirement {
        Objects.requireNonNull(category, "category");
        text = Text.required(text, "requirement text", MAX_LENGTH);
    }

    public static JobRequirement required(RequirementCategory category, String text) {
        return new JobRequirement(category, true, text);
    }

    public static JobRequirement preferred(RequirementCategory category, String text) {
        return new JobRequirement(category, false, text);
    }
}
