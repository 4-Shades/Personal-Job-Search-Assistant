package jobassistant.app.discovery;

import static jobassistant.testfixtures.FakeJobSource.page;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import jobassistant.app.jobs.JobIntake;
import jobassistant.app.port.HttpCall;
import jobassistant.domain.job.Job;
import jobassistant.domain.source.JobSourceEntry;
import jobassistant.domain.source.SourceId;
import jobassistant.domain.source.SourceKind;
import jobassistant.testfixtures.FakeJobSource;
import jobassistant.testfixtures.ImmediateTransactions;
import jobassistant.testfixtures.InMemoryDuplicateReviews;
import jobassistant.testfixtures.InMemoryJobRepository;
import jobassistant.testfixtures.InMemorySourceRepository;
import jobassistant.testfixtures.MutableClock;
import jobassistant.testfixtures.RecordingHttpGateway;
import jobassistant.testfixtures.RecordingSleeper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** TDD.md test list 6.8 and BDD.md section 5: fetch from permitted sources only, within their terms. */
@Tag("usecase")
@Tag("SRS-15")
@DisplayName("Discovering jobs")
class DiscoverJobsTest {

    private static final String FEED = "https://feeds.example.com/jobs.rss";
    private static final String BOARD = "https://unlisted.example.net/jobs";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-29T09:00:00Z"), ZoneOffset.UTC);
    private final RecordingSleeper sleeper = new RecordingSleeper(clock);
    private final RecordingHttpGateway http = new RecordingHttpGateway().timedBy(clock);
    private final InMemorySourceRepository sources = new InMemorySourceRepository();
    private final InMemoryJobRepository jobs = new InMemoryJobRepository();
    private final DiscoverJobs discover = new DiscoverJobs(new ImmediateTransactions(), sources,
            List.of(new FakeJobSource(SourceKind.RSS), new FakeJobSource(SourceKind.CAREER_PAGE)), http,
            new JobIntake(new ImmediateTransactions(), jobs, new InMemoryDuplicateReviews(), clock), clock, sleeper);

    private JobSourceEntry add(String name, String url, boolean permitted, int seconds) {
        JobSourceEntry entry = new JobSourceEntry(SourceId.random(), name, SourceKind.RSS, URI.create(url), permitted,
                Duration.ofSeconds(seconds));
        sources.save(entry);
        return entry;
    }

    private static String threeJobs() {
        return page("rss-1|Java Developer|Acme Corp|Manila|https://jobs.example.com/1|Build APIs.",
                "rss-2|QA Engineer|Acme Corp|Cebu|https://jobs.example.com/2|Test APIs.",
                "rss-3|Data Analyst|Example Co|Remote|https://jobs.example.com/3|Analyse data.");
    }

    private SourceReport only(DiscoveryRun run) {
        assertThat(run.reports()).hasSize(1);
        return run.reports().getFirst();
    }

    @Test
    @Tag("V6")
    @DisplayName("Scenario: a source not marked permitted is never fetched, and the run log says it was skipped")
    void notPermittedIsNotFetched() {
        add("Unlisted Board", BOARD, false, 5);
        http.page(BOARD, "text/plain", threeJobs());

        SourceReport report = only(discover.run());

        assertThat(http.calls()).isEmpty();
        assertThat(report.source()).isEqualTo("Unlisted Board");
        assertThat(report.outcome()).isEqualTo(SourceOutcome.SKIPPED_NOT_PERMITTED);
        assertThat(report.message()).isEqualTo("Skipped: not marked as permitted");
        assertThat(jobs.all()).isEmpty();
    }

    @Test
    @Tag("SRS-4")
    @Tag("SRS-17")
    @DisplayName("Scenario: a permitted feed with 3 new items saves 3 jobs with that source, normalized and found now")
    void permittedFeed() {
        add("Example RSS", FEED, true, 5);
        http.page(FEED, "application/rss+xml", threeJobs());

        SourceReport report = only(discover.run());

        assertThat(report.outcome()).isEqualTo(SourceOutcome.FETCHED);
        assertThat(report.saved()).isEqualTo(3);
        assertThat(report.message()).isEqualTo("3 new jobs");
        assertThat(jobs.all()).extracting(Job::source).containsOnly("Example RSS");
        Job first = jobs.all().getFirst();
        assertThat(first.sourceJobId()).hasValue("rss-1");
        assertThat(first.title()).hasValue("Java Developer");
        assertThat(first.url()).hasValue(URI.create("https://jobs.example.com/1"));
        assertThat(first.discoveredAt()).isEqualTo(clock.instant());
    }

    @Test
    @Tag("SRS-18")
    @Tag("V3")
    @DisplayName("a second run saves nothing new, and listings that cannot be used are counted")
    void secondRunAndRejected() {
        add("Example RSS", FEED, true, 5);
        http.page(FEED, "application/rss+xml", threeJobs());
        discover.run();
        http.page(FEED, "application/rss+xml", threeJobs() + "\nrss-4|No text|Acme Corp|Manila|https://jobs.example.com/4|");

        SourceReport report = only(discover.run());

        assertThat(jobs.all()).hasSize(3);
        assertThat(report.saved()).isZero();
        assertThat(report.alreadySaved()).isEqualTo(3);
        assertThat(report.rejected()).isEqualTo(1);
        assertThat(report.message()).isEqualTo("No new jobs, 3 already saved, 1 not usable");
    }

    @Test
    @DisplayName("every request is a plain GET with the application's generic name, and no cookies or credentials")
    void plainRequests() {
        add("Example RSS", FEED, true, 5);
        http.page(FEED, "application/rss+xml", threeJobs());

        discover.run();

        HttpCall call = http.calls().getFirst();
        assertThat(call.method()).isEqualTo("GET");
        assertThat(call.headers()).containsEntry("User-Agent", "personal-job-search-assistant")
                .doesNotContainKeys("Authorization", "Cookie", "Proxy-Authorization");
    }

    @Nested
    @Tag("SRS-16")
    @DisplayName("access controls")
    class AccessControls {

        @Test
        @DisplayName("Scenario: a redirect to a login form stops the source; no credentials are sent and no jobs saved")
        void loginRedirect() {
            add("Example RSS", FEED, true, 5);
            http.status(FEED, 302, Map.of("Location", "https://feeds.example.com/account/login?next=/jobs.rss"), "");

            SourceReport report = only(discover.run());

            assertThat(report.outcome()).isEqualTo(SourceOutcome.LOGIN_REQUIRED);
            assertThat(report.message()).isEqualTo("Stopped: the site asks for a login. Nothing was submitted.");
            assertThat(http.requestedUris()).containsExactly(FEED);
            assertThat(jobs.all()).isEmpty();
        }

        @Test
        @DisplayName("a page with a password field, or status 401, counts as a login wall")
        void loginPageAndUnauthorized() {
            add("Example RSS", FEED, true, 5);
            add("Other Feed", "https://other.example.org/feed", true, 5);
            http.page(FEED, "text/html", "<html><form><input type=\"password\" name=\"pw\"></form></html>");
            http.status("https://other.example.org/feed", 401, Map.of("WWW-Authenticate", "Basic"), "");

            DiscoveryRun run = discover.run();

            assertThat(run.reports()).extracting(SourceReport::outcome)
                    .containsExactly(SourceOutcome.LOGIN_REQUIRED, SourceOutcome.LOGIN_REQUIRED);
            assertThat(http.calls()).hasSize(2);
        }

        @Test
        @DisplayName("Scenario: a CAPTCHA challenge stops the source; it is not answered")
        void captcha() {
            add("Example RSS", FEED, true, 5);
            http.status(FEED, 403, Map.of("Content-Type", "text/html"),
                    "<html><div class=\"g-recaptcha\" data-sitekey=\"x\"></div></html>");

            SourceReport report = only(discover.run());

            assertThat(report.outcome()).isEqualTo(SourceOutcome.BLOCKED);
            assertThat(report.message())
                    .isEqualTo("Stopped: the site shows a CAPTCHA or another access check. It was not answered.");
            assertThat(http.calls()).hasSize(1);
        }

        @Test
        @DisplayName("a CAPTCHA in a successful page also stops the source")
        void captchaInPage() {
            add("Example RSS", FEED, true, 5);
            http.page(FEED, "text/html", "<html><script src=\"https://challenges.cloudflare.com/turnstile/v0/api.js\">"
                    + "</script></html>");

            assertThat(only(discover.run()).outcome()).isEqualTo(SourceOutcome.BLOCKED);
        }

        @Test
        @DisplayName("status 403 without a challenge is reported as refused access, not retried")
        void forbidden() {
            add("Example RSS", FEED, true, 5);
            http.status(FEED, 403, Map.of(), "Forbidden");

            SourceReport report = only(discover.run());

            assertThat(report.outcome()).isEqualTo(SourceOutcome.BLOCKED);
            assertThat(report.message()).isEqualTo("Stopped: the site refused access (status 403). It was not retried.");
            assertThat(http.calls()).hasSize(1);
        }

        @Test
        @DisplayName("a redirect within the same site is followed; a redirect to another site is not")
        void redirects() {
            add("Example RSS", FEED, true, 1);
            add("Moved Feed", "https://moved.example.org/feed", true, 1);
            http.status(FEED, 301, Map.of("Location", "/v2/jobs.rss"), "");
            http.page("https://feeds.example.com/v2/jobs.rss", "application/rss+xml", threeJobs());
            http.status("https://moved.example.org/feed", 302, Map.of("Location", "https://elsewhere.example/feed"), "");

            DiscoveryRun run = discover.run();

            assertThat(run.reports().get(0).saved()).isEqualTo(3);
            assertThat(run.reports().get(1).outcome()).isEqualTo(SourceOutcome.REDIRECTED_ELSEWHERE);
            assertThat(run.reports().get(1).message())
                    .isEqualTo("Stopped: the page moved to another site (elsewhere.example). It was not followed.");
            assertThat(http.requestedUris()).doesNotContain("https://elsewhere.example/feed");
        }
    }

    @Nested
    @Tag("SRS-83")
    @DisplayName("rate limits")
    class RateLimits {

        @Test
        @DisplayName("Scenario: with 1 request per 5 seconds, 3 pages are requested at least 5 seconds apart")
        void minimumInterval() {
            add("Example RSS", FEED, true, 5);
            http.page(FEED, "text/plain", page("a|A|Acme|Manila|https://j.example/a|x", "NEXT /jobs.rss?page=2"));
            http.page(FEED + "?page=2", "text/plain", page("b|B|Acme|Manila|https://j.example/b|x",
                    "NEXT /jobs.rss?page=3"));
            http.page(FEED + "?page=3", "text/plain", page("c|C|Acme|Manila|https://j.example/c|x"));

            SourceReport report = only(discover.run());

            assertThat(report.saved()).isEqualTo(3);
            List<Instant> times = http.callTimes();
            assertThat(times).hasSize(3);
            for (int i = 1; i < times.size(); i++) {
                assertThat(Duration.between(times.get(i - 1), times.get(i))).isGreaterThanOrEqualTo(Duration.ofSeconds(5));
            }
        }

        @Test
        @DisplayName("the interval also holds between runs, but other sources do not wait for it")
        void intervalAcrossRuns() {
            add("Example RSS", FEED, true, 5);
            http.page(FEED, "text/plain", threeJobs());
            discover.run();
            Instant first = http.callTimes().getFirst();

            discover.run();

            assertThat(Duration.between(first, http.callTimes().get(1))).isGreaterThanOrEqualTo(Duration.ofSeconds(5));
        }

        @Test
        @DisplayName("Scenario: status 429 with Retry-After: 60 means no request to that source for 60 seconds")
        void retryAfter() {
            add("Example RSS", FEED, true, 5);
            http.status(FEED, 429, Map.of("Retry-After", "60"), "");

            SourceReport limited = only(discover.run());
            assertThat(limited.outcome()).isEqualTo(SourceOutcome.RATE_LIMITED);
            assertThat(limited.message()).isEqualTo("Stopped: the site asked to slow down. No requests until 09:01:00.");

            clock.advance(Duration.ofSeconds(59));
            http.page(FEED, "text/plain", threeJobs());
            SourceReport paused = only(discover.run());
            assertThat(paused.outcome()).isEqualTo(SourceOutcome.PAUSED);
            assertThat(paused.message()).isEqualTo("Skipped: the site asked to wait until 09:01:00");
            assertThat(http.calls()).hasSize(1);

            clock.advance(Duration.ofSeconds(1));
            assertThat(only(discover.run()).saved()).isEqualTo(3);
            assertThat(http.calls()).hasSize(2);
        }

        @Test
        @DisplayName("Retry-After may be a date, and a 429 without it pauses for 60 seconds")
        void retryAfterForms() {
            add("Example RSS", FEED, true, 5);
            add("Other Feed", "https://other.example.org/feed", true, 5);
            http.status(FEED, 429, Map.of("Retry-After", "Tue, 29 Dec 2026 09:10:00 GMT"), "");
            http.status("https://other.example.org/feed", 429, Map.of(), "");

            DiscoveryRun run = discover.run();

            assertThat(run.reports().get(0).message()).endsWith("No requests until 09:10:00.");
            assertThat(run.reports().get(1).message()).endsWith("No requests until 09:01:00.");
        }

        @Test
        @DisplayName("a source is read for at most 10 pages per run")
        void pageLimit() {
            add("Example RSS", FEED, true, 1);
            for (int i = 1; i <= 12; i++) {
                String uri = i == 1 ? FEED : FEED + "?page=" + i;
                http.page(uri, "text/plain", page("id-" + i + "|Job " + i + "|Acme|Manila|https://j.example/" + i + "|x",
                        "NEXT /jobs.rss?page=" + (i + 1)));
            }

            assertThat(only(discover.run()).saved()).isEqualTo(10);
            assertThat(http.calls()).hasSize(10);
        }
    }

    @Nested
    @Tag("SRS-64")
    @DisplayName("failures")
    class Failures {

        @Test
        @DisplayName("one failing source does not stop the others, and the run records the failure")
        void failingSourceDoesNotStopOthers() {
            add("Broken Feed", "https://broken.example.org/feed", true, 5);
            add("Down Feed", "https://down.example.org/feed", true, 5);
            add("Example RSS", FEED, true, 5);
            http.page("https://broken.example.org/feed", "text/plain", "BROKEN");
            http.status("https://down.example.org/feed", 500, Map.of(), "oops");
            http.page(FEED, "text/plain", threeJobs());

            DiscoveryRun run = discover.run();

            assertThat(run.reports()).extracting(SourceReport::outcome)
                    .containsExactly(SourceOutcome.FAILED, SourceOutcome.FAILED, SourceOutcome.FETCHED);
            assertThat(run.reports().get(0).message())
                    .isEqualTo("Failed: The page could not be read as a test feed");
            assertThat(run.reports().get(1).message()).isEqualTo("Failed: the site answered with status 500");
            assertThat(jobs.all()).hasSize(3);
            assertThat(run.startedAt()).isEqualTo(Instant.parse("2026-12-29T09:00:00Z"));
        }

        @Test
        @DisplayName("a site that cannot be reached is reported")
        void offline() {
            add("Example RSS", FEED, true, 5);
            http.offline();

            assertThat(only(discover.run()).message()).isEqualTo("Failed: the site cannot be reached");
        }

        @Test
        @DisplayName("a source of a kind with no reader is reported, with no request")
        void noReader() {
            DiscoverJobs rssOnly = new DiscoverJobs(new ImmediateTransactions(), sources,
                    List.of(new FakeJobSource(SourceKind.RSS)), http,
                    new JobIntake(new ImmediateTransactions(), jobs, new InMemoryDuplicateReviews(), clock), clock,
                    sleeper);
            sources.save(new JobSourceEntry(SourceId.random(), "Careers", SourceKind.CAREER_PAGE,
                    URI.create("https://careers.example.com/"), true, Duration.ofSeconds(5)));

            assertThat(rssOnly.run().reports().getFirst().outcome()).isEqualTo(SourceOutcome.FAILED);
            assertThat(http.calls()).isEmpty();
        }
    }
}
