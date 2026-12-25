package jobassistant.infra.vault;

import java.nio.file.Path;

/** The data folder holds no vault, so setup has not been run there (SRS-57). */
public final class VaultNotFoundException extends VaultException {

    private static final long serialVersionUID = 1L;

    public VaultNotFoundException(Path folder) {
        super("No vault in " + folder);
    }
}
