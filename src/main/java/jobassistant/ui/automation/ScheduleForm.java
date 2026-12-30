package jobassistant.ui.automation;

import java.time.Duration;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import jobassistant.domain.workflow.Schedule;
import jobassistant.domain.workflow.Workflow;

/** The schedule of one workflow as the user edits it. */
public final class ScheduleForm {

    /** What the number counts. */
    public enum Unit {
        MINUTES("minutes", Duration.ofMinutes(1)),
        HOURS("hours", Duration.ofHours(1));

        private final String label;
        private final Duration length;

        Unit(String label, Duration length) {
            this.label = label;
            this.length = length;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    private final Workflow workflow;
    private final BooleanProperty enabled = new SimpleBooleanProperty();
    private final StringProperty every = new SimpleStringProperty("");
    private final ObjectProperty<Unit> unit = new SimpleObjectProperty<>(Unit.HOURS);
    private final ReadOnlyStringWrapper next = new ReadOnlyStringWrapper("");

    ScheduleForm(Workflow workflow) {
        this.workflow = workflow;
    }

    public Workflow workflow() {
        return workflow;
    }

    public BooleanProperty enabled() {
        return enabled;
    }

    public StringProperty every() {
        return every;
    }

    public ObjectProperty<Unit> unit() {
        return unit;
    }

    /** When it runs next, or that it is off. */
    public ReadOnlyStringProperty next() {
        return next.getReadOnlyProperty();
    }

    void showNext(String text) {
        next.set(text);
    }

    void show(Schedule schedule) {
        enabled.set(schedule.enabled());
        boolean wholeHours = schedule.every().toMinutes() % 60 == 0;
        unit.set(wholeHours ? Unit.HOURS : Unit.MINUTES);
        every.set(Long.toString(wholeHours ? schedule.every().toHours() : schedule.every().toMinutes()));
    }

    /** @throws IllegalArgumentException with a message for the user */
    Schedule read() {
        int number;
        try {
            number = Integer.parseInt(every.get().strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(workflow.label() + ": enter a whole number of minutes or hours");
        }
        try {
            return new Schedule(enabled.get(), unit.get().length.multipliedBy(number));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(workflow.label() + ": " + e.getMessage(), e);
        }
    }
}
