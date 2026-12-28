package jobassistant.ui.setup;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import jobassistant.app.port.OllamaEndpoint;
import jobassistant.app.setup.OllamaGuidance;
import jobassistant.ui.Async;

/** The Ollama address and model as typed, and the result of the last check (SRS-2, SRS-3). */
public final class OllamaCheckViewModel {

    private final Function<OllamaEndpoint, OllamaGuidance> checker;
    private final Executor background;
    private final Executor fx;
    private final StringProperty address = new SimpleStringProperty();
    private final StringProperty model = new SimpleStringProperty();
    private final StringProperty summary = new SimpleStringProperty("");
    private final ObservableList<String> steps = FXCollections.observableArrayList();
    private final BooleanProperty ready = new SimpleBooleanProperty();
    private final BooleanProperty checking = new SimpleBooleanProperty();

    /** The checker runs on the background executor, so it may be slow. */
    public OllamaCheckViewModel(Function<OllamaEndpoint, OllamaGuidance> checker, Executor background, Executor fx,
            OllamaEndpoint initial) {
        this.checker = Objects.requireNonNull(checker, "checker");
        this.background = Objects.requireNonNull(background, "background");
        this.fx = Objects.requireNonNull(fx, "fx");
        address.set(initial.address().toString());
        model.set(initial.model());
    }

    public StringProperty address() {
        return address;
    }

    public StringProperty model() {
        return model;
    }

    public StringProperty summary() {
        return summary;
    }

    public ObservableList<String> steps() {
        return steps;
    }

    public BooleanProperty ready() {
        return ready;
    }

    public BooleanProperty checking() {
        return checking;
    }

    /** The endpoint as typed, or empty after passing the problem to {@code onProblem}. */
    public Optional<OllamaEndpoint> endpoint(Consumer<String> onProblem) {
        try {
            return Optional.of(OllamaEndpoint.parse(nullToEmpty(address.get()), nullToEmpty(model.get())));
        } catch (IllegalArgumentException e) {
            onProblem.accept(e.getMessage());
            return Optional.empty();
        }
    }

    /** Checks Ollama at the endpoint as typed. */
    public void check() {
        Optional<OllamaEndpoint> endpoint = endpoint(problem -> show(new OllamaGuidance(false, problem, java.util.List.of())));
        if (endpoint.isEmpty()) {
            return;
        }
        checking.set(true);
        Async.run(background, fx, () -> checker.apply(endpoint.get()), this::show, failure -> show(
                new OllamaGuidance(false, "The check failed: " + failure.getMessage(), java.util.List.of())));
    }

    private void show(OllamaGuidance guidance) {
        checking.set(false);
        ready.set(guidance.ready());
        summary.set(guidance.summary());
        steps.setAll(guidance.steps());
    }

    private static String nullToEmpty(String text) {
        return text == null ? "" : text;
    }
}
