package jobassistant.ui.document;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import jobassistant.domain.document.DocumentVersion;

/** One saved version in the list. */
public record VersionRow(DocumentVersion version, String label) {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT);

    public VersionRow {
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(label, "label");
    }

    public static VersionRow of(DocumentVersion version, ZoneId zone) {
        return new VersionRow(version, version.kind().label() + ", version " + version.number() + ", "
                + TIME.format(version.createdAt().atZone(zone)));
    }

    /** What the list shows. */
    @Override
    public String toString() {
        return label;
    }
}
