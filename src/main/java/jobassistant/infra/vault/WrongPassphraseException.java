package jobassistant.infra.vault;

/** SRS-58: the passphrase does not unlock the vault. No file was opened or changed. */
public final class WrongPassphraseException extends VaultException {

    private static final long serialVersionUID = 1L;

    public WrongPassphraseException() {
        super("The passphrase is wrong");
    }
}
