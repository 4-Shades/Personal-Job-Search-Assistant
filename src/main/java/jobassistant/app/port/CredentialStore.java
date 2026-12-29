package jobassistant.app.port;

import java.util.Optional;

/** API keys and tokens, kept in the encrypted vault only (SRS-85). Use inside {@link Transactions}. */
public interface CredentialStore {

    Optional<String> get(String name);

    /** Adds or replaces the secret. */
    void save(String name, String secret);

    void delete(String name);
}
