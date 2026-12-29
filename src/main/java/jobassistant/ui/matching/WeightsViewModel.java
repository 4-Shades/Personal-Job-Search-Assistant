package jobassistant.ui.matching;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import jobassistant.app.matching.ManageWeights;
import jobassistant.domain.match.Factor;
import jobassistant.domain.match.InvalidWeightsException;
import jobassistant.domain.match.Weights;

/** The factor weights in Settings, with a running total (SRS-29). */
public final class WeightsViewModel {

    /** Short decimals only: a huge exponent would make adding the weights up very slow. */
    private static final Pattern NUMBER = Pattern.compile("-?(\\d{1,3}(\\.\\d{0,6})?|\\.\\d{1,6})");

    private final ManageWeights manage;
    private final Runnable changed;
    private final Map<Factor, StringProperty> weights = new EnumMap<>(Factor.class);
    private final StringBinding total;
    private final ReadOnlyStringWrapper message = new ReadOnlyStringWrapper("");

    /** @param changed run after new weights are saved, to rescore the jobs */
    public WeightsViewModel(ManageWeights manage, Runnable changed) {
        this.manage = Objects.requireNonNull(manage, "manage");
        this.changed = Objects.requireNonNull(changed, "changed");
        for (Factor factor : Factor.values()) {
            weights.put(factor, new SimpleStringProperty(""));
        }
        total = Bindings.createStringBinding(this::describeTotal, weights.values().toArray(StringProperty[]::new));
    }

    public void load() {
        show(manage.current());
        message.set("");
    }

    public StringProperty weight(Factor factor) {
        return weights.get(factor);
    }

    /** The total of what is typed now, and what is wrong with it. */
    public StringBinding total() {
        return total;
    }

    public ReadOnlyStringProperty message() {
        return message.getReadOnlyProperty();
    }

    /** Fills in the default weights; they are used once saved. */
    public void useDefaults() {
        show(Weights.defaults());
        message.set("");
    }

    public void save() {
        Map<Factor, Double> typed = new EnumMap<>(Factor.class);
        for (Factor factor : Factor.values()) {
            Optional<BigDecimal> value = number(factor);
            if (value.isEmpty()) {
                message.set("Enter a number such as 0.25 for " + factor.displayName());
                return;
            }
            typed.put(factor, value.get().doubleValue());
        }
        try {
            manage.save(Weights.of(typed.get(Factor.SKILLS), typed.get(Factor.TECHNOLOGY),
                    typed.get(Factor.EXPERIENCE), typed.get(Factor.PROJECTS), typed.get(Factor.CAREER)));
        } catch (InvalidWeightsException e) {
            message.set(e.getMessage());
            return;
        }
        message.set("Weights saved. Every analyzed job is scored with them.");
        changed.run();
    }

    private void show(Weights shown) {
        shown.asMap().forEach((factor, weight) -> weights.get(factor).set(plain(BigDecimal.valueOf(weight))));
    }

    private String describeTotal() {
        BigDecimal sum = BigDecimal.ZERO;
        for (Factor factor : Factor.values()) {
            Optional<BigDecimal> value = number(factor);
            if (value.isEmpty()) {
                return "Total: enter a number such as 0.25 for each weight";
            }
            sum = sum.add(value.get());
        }
        boolean valid = sum.subtract(BigDecimal.ONE).abs().compareTo(BigDecimal.valueOf(Weights.TOLERANCE)) <= 0;
        return "Total: " + plain(sum) + (valid ? "" : ". The weights must total 1.00.");
    }

    private Optional<BigDecimal> number(Factor factor) {
        String text = weights.get(factor).get().strip();
        return NUMBER.matcher(text).matches() ? Optional.of(new BigDecimal(text)) : Optional.empty();
    }

    /** At least two decimals: 0.30, and 0.125. */
    private static String plain(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.setScale(Math.max(2, stripped.scale()), RoundingMode.UNNECESSARY).toPlainString();
    }
}
