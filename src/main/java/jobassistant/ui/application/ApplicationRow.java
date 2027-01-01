package jobassistant.ui.application;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import jobassistant.app.application.ApplicationEntry;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.application.PackageId;

/** One application in the list. */
public record ApplicationRow(ApplicationEntry entry, ZoneId zone) {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT);

    public ApplicationRow {
        Objects.requireNonNull(entry, "entry");
        Objects.requireNonNull(zone, "zone");
    }

    PackageId id() {
        return entry.application().id();
    }

    ApplicationPackage content() {
        return entry.application().content();
    }

    public String position() {
        return entry.job().title().orElse("Untitled job");
    }

    public String company() {
        return entry.job().company().orElse("Not stated");
    }

    public String status() {
        return switch (entry.status()) {
            case PREPARING -> "Preparing";
            case READY -> "Ready";
            case APPLIED -> "Applied";
        };
    }

    /** When it was sent, or else prepared. */
    public String date() {
        return time(entry.application().appliedAt().orElse(entry.application().preparedAt()), zone);
    }

    static String time(Instant at, ZoneId zone) {
        return TIME.format(at.atZone(zone));
    }
}
