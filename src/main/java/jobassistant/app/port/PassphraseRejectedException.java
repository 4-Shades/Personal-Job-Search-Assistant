package jobassistant.app.port;

/** SRS-58: the passphrase does not unlock the vault. */
public final class PassphraseRejectedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public PassphraseRejectedException() {
        super("The passphrase is wrong");
    }
}
