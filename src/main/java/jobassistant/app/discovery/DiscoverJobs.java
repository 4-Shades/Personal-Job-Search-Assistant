package jobassistant.app.discovery;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import jobassistant.app.jobs.IntakeOutcome;
import jobassistant.app.jobs.JobIntake;
import jobassistant.app.port.HttpCall;
import jobassistant.app.port.HttpFailureException;
import jobassistant.app.port.HttpGateway;
import jobassistant.app.port.HttpReply;
import jobassistant.app.port.JobSource;
import jobassistant.app.port.ParsedPage;
import jobassistant.app.port.Sleeper;
import jobassistant.app.port.SourceRepository;
import jobassistant.app.port.Transactions;
import jobassistant.app.port.UnreadablePageException;
import jobassistant.domain.job.Listing;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceKind;

/**
 * One discovery run over the source list (TDD.md test list 6.8). A source not marked permitted
 * gets no request (SRS-15, V6). Requests are plain GETs with the application's generic name and
 * no cookies or credentials. Redirects are followed by hand, within the source's site only, so a
 * login redirect is seen and stopped at (SRS-16). Each source keeps its own pace (SRS-83), and one
 * failing source does not stop the others. Listings go through {@link JobIntake}, which normalizes
 * them (SRS-17) and drops duplicates (SRS-18).
 *
 * <p>Keep one instance while the application is open: it remembers each source's last request and
 * any pause a site asked for, across runs. Run it off the interface thread, since it waits.
 */
public final class DiscoverJobs {

    public static final String USER_AGENT = "personal-job-search-assistant";
    static final int MAX_PAGES = 10;
    static final int MAX_REDIRECTS = 5;

    private static final Map<SourceKind, String> ACCEPT = Map.of(
            SourceKind.RSS, "application/rss+xml, application/atom+xml, application/xml;q=0.9, */*;q=0.1",
            SourceKind.CAREER_PAGE, "text/html, application/xhtml+xml;q=0.9, */*;q=0.1");

    private final Transactions transactions;
    private final SourceRepository sources;
    private final Map<SourceKind, JobSource> readers = new EnumMap<>(SourceKind.class);
    private final HttpGateway http;
    private final JobIntake intake;
    private final Clock clock;
    private final SourcePacer pacer;
    private final DateTimeFormatter time;

    /** @param http a gateway that does not follow redirects itself */
    public DiscoverJobs(Transactions transactions, SourceRepository sources, List<JobSource> readers,
            HttpGateway http, JobIntake intake, Clock clock, Sleeper sleeper) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.sources = Objects.requireNonNull(sources, "sources");
        readers.forEach(reader -> this.readers.put(reader.kind(), reader));
        this.http = Objects.requireNonNull(http, "http");
        this.intake = Objects.requireNonNull(intake, "intake");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.pacer = new SourcePacer(clock, Objects.requireNonNull(sleeper, "sleeper"));
        this.time = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT).withZone(clock.getZone());
    }

    /** The time zone that reports use for times. */
    public ZoneId zone() {
        return clock.getZone();
    }

    public synchronized DiscoveryRun run() {
        Instant started = clock.instant();
        List<JobSourceEntry> list = transactions.inTransaction(sources::findAll);
        List<SourceReport> reports = new ArrayList<>();
        for (JobSourceEntry source : list) {
            reports.add(read(source));
        }
        return new DiscoveryRun(started, reports);
    }

    private SourceReport read(JobSourceEntry source) {
        Tally tally = new Tally(source.name());
        if (!source.permitted()) {
            return tally.end(SourceOutcome.SKIPPED_NOT_PERMITTED, "Skipped: not marked as permitted");
        }
        Optional<Instant> paused = pacer.pausedUntil(source.id());
        if (paused.isPresent()) {
            return tally.end(SourceOutcome.PAUSED, "Skipped: the site asked to wait until " + time.format(paused.get()));
        }
        JobSource reader = readers.get(source.kind());
        if (reader == null) {
            return tally.end(SourceOutcome.FAILED, "Failed: this kind of source cannot be read yet");
        }
        Set<URI> seen = new HashSet<>();
        Optional<URI> page = Optional.of(source.url());
        for (int pages = 0; pages < MAX_PAGES && page.isPresent() && seen.add(page.get()); pages++) {
            URI current = page.get();
            HttpReply reply;
            int redirects = 0;
            while (true) {
                try {
                    pacer.awaitTurn(source.id(), source.minInterval());
                    reply = http.send(HttpCall.get(current, Map.of("User-Agent", USER_AGENT,
                            "Accept", ACCEPT.get(source.kind()))));
                } catch (HttpFailureException e) {
                    return tally.end(SourceOutcome.FAILED, "Failed: the site cannot be reached");
                }
                AccessCheck.Verdict verdict = AccessCheck.classify(reply, current, clock.instant());
                if (!(verdict instanceof AccessCheck.Verdict.Redirect redirect)) {
                    Optional<SourceReport> stop = stopFor(verdict, source, tally);
                    if (stop.isPresent()) {
                        return stop.get();
                    }
                    break;
                }
                URI target = redirect.target();
                if (AccessCheck.isLoginPage(target)) {
                    return tally.end(SourceOutcome.LOGIN_REQUIRED, LOGIN);
                }
                if (!sameSite(target, source.url())) {
                    return tally.end(SourceOutcome.REDIRECTED_ELSEWHERE, "Stopped: the page moved to another site ("
                            + target.getHost() + "). It was not followed.");
                }
                if (++redirects > MAX_REDIRECTS) {
                    return tally.end(SourceOutcome.FAILED, "Failed: the site redirected too many times");
                }
                current = target;
            }
            ParsedPage parsed;
            try {
                parsed = reader.read(source.name(), current, reply.body());
            } catch (UnreadablePageException e) {
                return tally.end(SourceOutcome.FAILED, "Failed: " + e.getMessage());
            }
            parsed.listings().forEach(tally::take);
            page = parsed.nextPage().filter(next -> sameSite(next, source.url()));
        }
        return tally.end(SourceOutcome.FETCHED, tally.summary());
    }

    private static final String LOGIN = "Stopped: the site asks for a login. Nothing was submitted.";

    private Optional<SourceReport> stopFor(AccessCheck.Verdict verdict, JobSourceEntry source, Tally tally) {
        return switch (verdict) {
            case AccessCheck.Verdict.Readable readable -> Optional.empty();
            case AccessCheck.Verdict.Login login -> Optional.of(tally.end(SourceOutcome.LOGIN_REQUIRED, LOGIN));
            case AccessCheck.Verdict.Captcha captcha -> Optional.of(tally.end(SourceOutcome.BLOCKED,
                    "Stopped: the site shows a CAPTCHA or another access check. It was not answered."));
            case AccessCheck.Verdict.Refused refused -> Optional.of(tally.end(SourceOutcome.BLOCKED,
                    "Stopped: the site refused access (status " + refused.status() + "). It was not retried."));
            case AccessCheck.Verdict.SlowDown slowDown -> {
                pacer.pause(source.id(), slowDown.until());
                yield Optional.of(tally.end(SourceOutcome.RATE_LIMITED,
                        "Stopped: the site asked to slow down. No requests until " + time.format(slowDown.until()) + "."));
            }
            case AccessCheck.Verdict.Error error -> Optional.of(tally.end(SourceOutcome.FAILED,
                    "Failed: the site answered with status " + error.status()));
            case AccessCheck.Verdict.Redirect redirect -> throw new IllegalStateException("handled by the caller");
        };
    }

    /** The same host as the source's address; a move from http to https is allowed. */
    private static boolean sameSite(URI target, URI sourceUrl) {
        String scheme = target.getScheme() == null ? "" : target.getScheme().toLowerCase(Locale.ROOT);
        return (scheme.equals("http") || scheme.equals("https")) && target.getHost() != null
                && target.getHost().equalsIgnoreCase(sourceUrl.getHost());
    }

    /** Counts what one source's listings became. */
    private final class Tally {

        private final String source;
        private int saved;
        private int alreadySaved;
        private int flagged;
        private int rejected;

        Tally(String source) {
            this.source = source;
        }

        void take(Listing listing) {
            switch (intake.accept(listing)) {
                case IntakeOutcome.Saved result -> {
                    saved++;
                    if (!result.possibleDuplicateOf().isEmpty()) {
                        flagged++;
                    }
                }
                case IntakeOutcome.Duplicate duplicate -> alreadySaved++;
                case IntakeOutcome.Rejected reason -> rejected++;
            }
        }

        String summary() {
            StringBuilder text = new StringBuilder(saved == 0 ? "No new jobs" : count(saved, "new job", "new jobs"));
            if (alreadySaved > 0) {
                text.append(", ").append(alreadySaved).append(" already saved");
            }
            if (flagged > 0) {
                text.append(", ").append(count(flagged, "possible duplicate", "possible duplicates"));
            }
            if (rejected > 0) {
                text.append(", ").append(rejected).append(" not usable");
            }
            return text.toString();
        }

        SourceReport end(SourceOutcome outcome, String message) {
            return new SourceReport(source, outcome, message, saved, alreadySaved, flagged, rejected);
        }

        private static String count(int n, String one, String many) {
            return n + " " + (n == 1 ? one : many);
        }
    }
}
