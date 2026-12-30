package jobassistant.ui.automation;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import jobassistant.app.port.SkipNotice.Reason;
import jobassistant.app.port.SkipNotice;

/**
 * What to say about skipped headless runs (SRS-63). A task that starts every few minutes is skipped each
 * time while the window is open, so each reason is announced once; the count goes on in the tab.
 */
final class SkipReport {

    private final Function<Instant, String> time;
    private final Map<Reason, Integer> counts = new EnumMap<>(Reason.class);
    private final Map<Reason, Instant> last = new EnumMap<>(Reason.class);
    private final Deque<Reason> toAnnounce = new ArrayDeque<>();

    SkipReport(Function<Instant, String> time) {
        this.time = time;
    }

    void add(List<SkipNotice> notices) {
        for (SkipNotice notice : notices) {
            if (counts.merge(notice.reason(), 1, Integer::sum) == 1) {
                toAnnounce.add(notice.reason());
            }
            last.put(notice.reason(), notice.at());
        }
    }

    /** The next reason not announced yet. */
    Optional<String> next() {
        return Optional.ofNullable(toAnnounce.poll()).map(this::text);
    }

    String summary() {
        return counts.keySet().stream().map(this::text).collect(Collectors.joining("\n"));
    }

    private String text(Reason reason) {
        int count = counts.get(reason);
        return (count == 1 ? "A scheduled run without a window was skipped at "
                : count + " scheduled runs without a window were skipped, the last at ")
                + time.apply(last.get(reason)) + ", because " + switch (reason) {
                    case ALREADY_OPEN -> "the application was already open. It runs what is due itself.";
                    case NOT_UNLOCKED -> "the passphrase was missing or wrong.";
                };
    }
}
