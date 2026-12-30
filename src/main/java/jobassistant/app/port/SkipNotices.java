package jobassistant.app.port;

import java.nio.file.Path;
import java.util.List;

/** Passes notices from a headless run to the interface, outside the vault, which that run could not open. */
public interface SkipNotices {

    void leave(Path dataFolder, SkipNotice notice);

    /** The notices left since the last call, oldest first. Each is given once. */
    List<SkipNotice> take(Path dataFolder);
}
