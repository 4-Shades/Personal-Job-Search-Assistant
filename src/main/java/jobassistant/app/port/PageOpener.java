package jobassistant.app.port;

import java.net.URI;

/** Shows a web page in the user's browser. It passes on the address and nothing else (SRS-48, SRS-86). */
@FunctionalInterface
public interface PageOpener {

    /** @throws PageNotOpenedException with a reason to show the user */
    void open(URI page);
}
