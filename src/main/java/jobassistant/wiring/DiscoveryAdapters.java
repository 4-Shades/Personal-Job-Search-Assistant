package jobassistant.wiring;

import java.util.List;
import java.util.Objects;
import jobassistant.app.port.HttpGateway;
import jobassistant.app.port.JobSource;
import jobassistant.app.port.Sleeper;
import jobassistant.infra.discovery.CareerPageJobSource;
import jobassistant.infra.discovery.RssJobSource;
import jobassistant.infra.http.JdkHttpGateway;

/**
 * What job discovery uses: a gateway that does not follow redirects itself (SRS-16), the page
 * readers, and a way to wait between requests (SRS-83).
 */
public record DiscoveryAdapters(HttpGateway http, List<JobSource> readers, Sleeper sleeper) {

    public DiscoveryAdapters {
        Objects.requireNonNull(http, "http");
        readers = List.copyOf(readers);
        Objects.requireNonNull(sleeper, "sleeper");
    }

    /** The RSS and career page readers over this gateway. */
    public static DiscoveryAdapters standard(HttpGateway http, Sleeper sleeper) {
        return new DiscoveryAdapters(http, List.of(new RssJobSource(), new CareerPageJobSource()), sleeper);
    }

    public static DiscoveryAdapters production() {
        return standard(JdkHttpGateway.withoutRedirects(), Sleeper.threadSleep());
    }
}
