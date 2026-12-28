package jobassistant.infra.persistence;

import java.net.URI;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.SettingsRepository;

/** Settings as key and value rows in {@code app_setting}. */
public final class JdbcSettingsRepository implements SettingsRepository {

    private static final String OLLAMA_ADDRESS = "ollama.address";
    private static final String OLLAMA_MODEL = "ollama.model";

    private final JdbcTransactions transactions;

    public JdbcSettingsRepository(JdbcTransactions transactions) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public OllamaEndpoint ollamaEndpoint() {
        Map<String, String> values = Jdbc.call(() -> {
            Map<String, String> found = new HashMap<>();
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT setting_key, setting_value FROM app_setting WHERE setting_key IN (?, ?)")) {
                select.setString(1, OLLAMA_ADDRESS);
                select.setString(2, OLLAMA_MODEL);
                try (ResultSet rows = select.executeQuery()) {
                    while (rows.next()) {
                        found.put(rows.getString(1), rows.getString(2));
                    }
                }
            }
            return found;
        });
        OllamaEndpoint defaults = OllamaEndpoint.defaults();
        return new OllamaEndpoint(
                values.containsKey(OLLAMA_ADDRESS) ? URI.create(values.get(OLLAMA_ADDRESS)) : defaults.address(),
                values.getOrDefault(OLLAMA_MODEL, defaults.model()));
    }

    @Override
    public void saveOllamaEndpoint(OllamaEndpoint endpoint) {
        Objects.requireNonNull(endpoint, "endpoint");
        put(OLLAMA_ADDRESS, endpoint.address().toString());
        put(OLLAMA_MODEL, endpoint.model());
    }

    private void put(String key, String value) {
        Jdbc.run(() -> {
            try (PreparedStatement merge = transactions.connection().prepareStatement(
                    "MERGE INTO app_setting (setting_key, setting_value) KEY (setting_key) VALUES (?, ?)")) {
                merge.setString(1, key);
                merge.setString(2, value);
                merge.executeUpdate();
            }
        });
    }
}
