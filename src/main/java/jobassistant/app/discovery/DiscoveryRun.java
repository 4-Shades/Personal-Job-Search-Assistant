package jobassistant.app.discovery;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** The result of one discovery run: a report per source, in list order (SRS-64). */
public record DiscoveryRun(Instant startedAt, List<SourceReport> reports) {

    public DiscoveryRun {
        Objects.requireNonNull(startedAt, "startedAt");
        reports = List.copyOf(reports);
    }

    public int saved() {
        return reports.stream().mapToInt(SourceReport::saved).sum();
    }
}
