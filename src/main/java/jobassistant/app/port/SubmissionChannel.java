package jobassistant.app.port;

import java.util.Objects;
import jobassistant.domain.application.ApplicationPackage;

/** Sends a package to an employer or portal. Only {@code SubmitApplication} may call it (SRS-46). */
@FunctionalInterface
public interface SubmissionChannel {

    /** Any exception counts as {@link Result.Unknown}. */
    Result submit(ApplicationPackage application);

    /** What is known afterwards. */
    sealed interface Result {

        record Sent() implements Result {
        }

        /** The receiver certainly did not get it, so it may be tried again. */
        record NotSent(String reason) implements Result {

            public NotSent {
                Objects.requireNonNull(reason, "reason");
            }
        }

        /** It may have arrived, so it is not tried again automatically (assumption A10). */
        record Unknown() implements Result {
        }
    }
}
