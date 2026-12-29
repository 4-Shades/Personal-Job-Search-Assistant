package jobassistant.ui.matching;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import jobassistant.app.matching.ManageWeights;
import jobassistant.app.port.VaultSession;
import jobassistant.domain.match.Factor;
import jobassistant.domain.match.Weights;
import jobassistant.testfixtures.FakeVaults;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** BDD.md section 7: the weights form (SRS-29). */
@Tag("unit")
@Tag("SRS-29")
@DisplayName("Weights form")
class WeightsViewModelTest {

    private final VaultSession vault = new FakeVaults().create(Path.of("data"), "correct horse".toCharArray());
    private final ManageWeights manage = new ManageWeights(vault.transactions(), vault.settings());
    private final AtomicInteger rescored = new AtomicInteger();
    private final WeightsViewModel model = new WeightsViewModel(manage, rescored::incrementAndGet);

    @BeforeEach
    void load() {
        model.load();
    }

    private void set(String... weights) {
        for (Factor factor : Factor.values()) {
            model.weight(factor).set(weights[factor.ordinal()]);
        }
    }

    @Test
    @DisplayName("starts with the saved weights and their total")
    void saved() {
        assertThat(model.weight(Factor.SKILLS).get()).isEqualTo("0.30");
        assertThat(model.weight(Factor.CAREER).get()).isEqualTo("0.10");
        assertThat(model.total().get()).isEqualTo("Total: 1.00");
    }

    @Test
    @DisplayName("Scenario: weights that total 1.10 are rejected, and the saved ones stay")
    void rejected() {
        model.weight(Factor.SKILLS).set("0.40");
        assertThat(model.total().get()).as("before saving").isEqualTo("Total: 1.10. The weights must total 1.00.");

        model.save();

        assertThat(model.message().get()).isEqualTo("The weights total 1.10 and must total 1.00");
        assertThat(manage.current()).isEqualTo(Weights.defaults());
        assertThat(rescored).hasValue(0);
    }

    @Test
    @DisplayName("Scenario: valid new weights are saved and every job is rescored")
    void accepted() {
        set("0.20", ".2", "0.2", "0.20", " 0.20 ");

        model.save();

        assertThat(manage.current()).isEqualTo(Weights.of(0.2, 0.2, 0.2, 0.2, 0.2));
        assertThat(model.message().get()).isEqualTo("Weights saved. Every analyzed job is scored with them.");
        assertThat(rescored).hasValue(1);
    }

    @Test
    @DisplayName("what is not a number, or negative, is named and not saved")
    void notANumber() {
        set("0.30", "a lot", "0.20", "0.15", "0.10");
        assertThat(model.total().get()).isEqualTo("Total: enter a number such as 0.25 for each weight");
        model.save();
        assertThat(model.message().get()).isEqualTo("Enter a number such as 0.25 for Technology (T)");

        set("1.20", "-0.20", "0", "0", "0");
        model.save();
        assertThat(model.message().get()).isEqualTo("The weight for Technology (T) must not be negative");

        set("1e999999999", "0", "0", "0", "0");
        model.save();
        assertThat(model.message().get()).isEqualTo("Enter a number such as 0.25 for Skills (S)");
        assertThat(manage.current()).isEqualTo(Weights.defaults());
    }

    @Test
    @DisplayName("the defaults can be filled in again")
    void defaults() {
        set("0.20", "0.20", "0.20", "0.20", "0.20");
        model.save();

        model.useDefaults();
        assertThat(model.weight(Factor.SKILLS).get()).isEqualTo("0.30");
        model.save();

        assertThat(manage.current()).isEqualTo(Weights.defaults());
    }
}
