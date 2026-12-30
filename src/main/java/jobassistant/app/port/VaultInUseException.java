package jobassistant.app.port;

/** Another process, or another window, has the vault open (SRS-63). Nothing was read or changed. */
public class VaultInUseException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public VaultInUseException() {
        super("The vault is already open in another window or in a scheduled run");
    }
}
