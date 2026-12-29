package jobassistant.ui.jobs;

import java.util.Objects;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceKind;

/** One job source in the list, with its permission in words (SRS-14). */
public record SourceRow(JobSourceEntry entry) {

    public SourceRow {
        Objects.requireNonNull(entry, "entry");
    }

    static String kindLabel(SourceKind kind) {
        return switch (kind) {
            case RSS -> "RSS or Atom feed";
            case CAREER_PAGE -> "Career page";
        };
    }

    public String label() {
        String permission = entry.permitted() ? "permitted" : "not permitted, never fetched";
        return entry.name() + ": " + kindLabel(entry.kind()) + ", " + permission + ", at most 1 request every "
                + entry.minInterval().toSeconds() + " s";
    }

    @Override
    public String toString() {
        return label();
    }
}
