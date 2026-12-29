package jobassistant.testfixtures;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import jobassistant.app.port.CredentialStore;

/** Credentials kept in memory. */
public final class InMemoryCredentialStore implements CredentialStore {

    private final Map<String, String> secrets = new HashMap<>();

    @Override
    public synchronized Optional<String> get(String name) {
        return Optional.ofNullable(secrets.get(name));
    }

    @Override
    public synchronized void save(String name, String secret) {
        secrets.put(name, secret);
    }

    @Override
    public synchronized void delete(String name) {
        secrets.remove(name);
    }
}
