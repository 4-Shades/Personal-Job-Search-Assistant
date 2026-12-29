package jobassistant.app.port;

import java.net.URI;
import jobassistant.domain.source.SourceKind;

/**
 * Reads one fetched page of a source into listings (SRS-4). Fetching, permission and pacing are
 * done by discovery, not here, so a reader can never make a request of its own.
 */
public interface JobSource {

    SourceKind kind();

    /**
     * @param sourceName set as each listing's source
     * @param page       the page's address, for resolving relative links
     * @throws UnreadablePageException if the body is not what this kind of source publishes
     */
    ParsedPage read(String sourceName, URI page, String body);
}
