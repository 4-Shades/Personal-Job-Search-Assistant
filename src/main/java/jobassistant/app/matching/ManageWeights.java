package jobassistant.app.matching;

import java.util.Objects;
import jobassistant.app.port.SettingsRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.match.Weights;

/** The factor weights the user has chosen (SRS-29). {@link Weights} itself refuses any that do not total 1.00. */
public final class ManageWeights {

    private final Transactions transactions;
    private final SettingsRepository settings;

    public ManageWeights(Transactions transactions, SettingsRepository settings) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    public Weights current() {
        return transactions.inTransaction(settings::weights);
    }

    public void save(Weights weights) {
        Objects.requireNonNull(weights, "weights");
        transactions.run(() -> settings.saveWeights(weights));
    }
}
