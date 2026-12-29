package jobassistant.app.discovery;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import jobassistant.app.port.SourceRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.UserEdit;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceId;
import jobassistant.domain.source.SourceKind;

/**
 * The job source list (SRS-14). Marking a source permitted records the user's own reading of the
 * site's terms, so it takes a {@link UserEdit}: no import or scheduled run can grant permission.
 */
public final class ManageSources {

    public static final Duration DEFAULT_INTERVAL = Duration.ofSeconds(5);
    private static final String URL_MESSAGE = "Enter the source's web address, starting with http:// or https://";

    private final Transactions transactions;
    private final SourceRepository repository;

    public ManageSources(Transactions transactions, SourceRepository repository) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    public List<JobSourceEntry> all() {
        return transactions.inTransaction(repository::findAll);
    }

    /** @param intervalSeconds whole seconds between requests; empty for the default of 5 */
    public JobSourceEntry add(String name, SourceKind kind, String url, boolean permitted, String intervalSeconds,
            UserEdit edit) {
        Objects.requireNonNull(edit, "edit");
        JobSourceEntry entry = new JobSourceEntry(SourceId.random(), name == null ? "" : name, kind, uri(url),
                permitted, interval(intervalSeconds));
        return transactions.inTransaction(() -> {
            String key = entry.name().toLowerCase(Locale.ROOT);
            if (repository.findAll().stream().anyMatch(other -> other.name().toLowerCase(Locale.ROOT).equals(key))) {
                throw new IllegalArgumentException("A source named \"" + entry.name() + "\" is already in the list");
            }
            repository.save(entry);
            return entry;
        });
    }

    public JobSourceEntry setPermitted(SourceId id, boolean permitted, UserEdit edit) {
        Objects.requireNonNull(edit, "edit");
        return transactions.inTransaction(() -> {
            JobSourceEntry changed = repository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("That source is no longer in the list"))
                    .withPermitted(permitted);
            repository.save(changed);
            return changed;
        });
    }

    public void remove(SourceId id) {
        transactions.run(() -> repository.delete(id));
    }

    private static URI uri(String url) {
        try {
            return new URI(url == null ? "" : url.strip());
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException(URL_MESSAGE, e);
        }
    }

    private static Duration interval(String seconds) {
        String text = seconds == null ? "" : seconds.strip();
        if (text.isEmpty()) {
            return DEFAULT_INTERVAL;
        }
        try {
            return Duration.ofSeconds(Long.parseLong(text));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(JobSourceEntry.INTERVAL_MESSAGE, e);
        }
    }
}
