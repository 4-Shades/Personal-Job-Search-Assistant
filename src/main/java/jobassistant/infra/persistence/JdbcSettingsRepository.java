package jobassistant.infra.persistence;

import java.net.URI;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import jobassistant.app.port.MailSettings;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.port.SettingsRepository;
import jobassistant.domain.match.Factor;
import jobassistant.domain.match.Weights;
import jobassistant.domain.workflow.Schedule;
import jobassistant.domain.workflow.Workflow;

/** Settings as key and value rows in {@code app_setting}. */
public final class JdbcSettingsRepository implements SettingsRepository {

    private static final String OLLAMA_ADDRESS = "ollama.address";
    private static final String OLLAMA_MODEL = "ollama.model";
    private static final String TRAY = "tray.mode";
    private static final String MAIL = "mail.";

    private final JdbcTransactions transactions;

    public JdbcSettingsRepository(JdbcTransactions transactions) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public OllamaEndpoint ollamaEndpoint() {
        Map<String, String> values = all();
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

    @Override
    public Weights weights() {
        Map<String, String> values = all();
        double[] stored = new double[Factor.values().length];
        for (Factor factor : Factor.values()) {
            String value = values.get(weightKey(factor));
            if (value == null) {
                return Weights.defaults();
            }
            stored[factor.ordinal()] = Double.parseDouble(value);
        }
        return Weights.of(stored[0], stored[1], stored[2], stored[3], stored[4]);
    }

    /** Use inside a transaction, so that all five are stored or none. */
    @Override
    public void saveWeights(Weights weights) {
        Objects.requireNonNull(weights, "weights");
        weights.asMap().forEach((factor, weight) -> put(weightKey(factor), Double.toString(weight)));
    }

    @Override
    public Schedule schedule(Workflow workflow) {
        String every = all().get(scheduleKey(workflow));
        if (every == null) {
            return Schedule.off();
        }
        // "on 360": switched on, every 360 minutes.
        String[] parts = every.split(" ");
        return new Schedule(parts[0].equals("on"), Duration.ofMinutes(Long.parseLong(parts[1])));
    }

    @Override
    public void saveSchedule(Workflow workflow, Schedule schedule) {
        put(scheduleKey(workflow), (schedule.enabled() ? "on " : "off ") + schedule.every().toMinutes());
    }

    @Override
    public boolean trayMode() {
        return Boolean.parseBoolean(all().get(TRAY));
    }

    @Override
    public void saveTrayMode(boolean on) {
        put(TRAY, Boolean.toString(on));
    }

    @Override
    public Optional<MailSettings> mail() {
        Map<String, String> values = all();
        return values.containsKey(MAIL + "server") ? Optional.of(new MailSettings(
                Boolean.parseBoolean(values.get(MAIL + "enabled")), values.get(MAIL + "server"),
                Integer.parseInt(values.get(MAIL + "port")), MailSettings.Security.valueOf(values.get(MAIL + "security")),
                values.get(MAIL + "address"), values.get(MAIL + "username"))) : Optional.empty();
    }

    /** Use inside a transaction, so that all are stored or none. */
    @Override
    public void saveMail(MailSettings mail) {
        put(MAIL + "enabled", Boolean.toString(mail.enabled()));
        put(MAIL + "server", mail.server());
        put(MAIL + "port", Integer.toString(mail.port()));
        put(MAIL + "security", mail.security().name());
        put(MAIL + "address", mail.address());
        put(MAIL + "username", mail.username());
    }

    private static String scheduleKey(Workflow workflow) {
        return "schedule." + workflow.name();
    }

    private static String weightKey(Factor factor) {
        return "weight." + factor.code();
    }

    private Map<String, String> all() {
        return Jdbc.call(() -> {
            Map<String, String> found = new HashMap<>();
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT setting_key, setting_value FROM app_setting");
                    ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    found.put(rows.getString(1), rows.getString(2));
                }
            }
            return found;
        });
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
