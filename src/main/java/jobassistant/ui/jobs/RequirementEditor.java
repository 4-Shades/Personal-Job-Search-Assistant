package jobassistant.ui.jobs;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import jobassistant.app.jobs.JobNotFoundException;
import jobassistant.app.jobs.ManageJobs;
import jobassistant.domain.UserEdit;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobId;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.domain.job.WorkArrangement;

/** The form that corrects the selected job's requirements and what else it states (SRS-24). */
public final class RequirementEditor {

    private static final String SAVED = "Saved. The score is calculated again.";

    private final ManageJobs manage;
    private final Consumer<JobId> changed;
    private final ObjectProperty<JobRequirement> chosen = new SimpleObjectProperty<>();
    private final BooleanBinding canChange = chosen.isNotNull();
    private final ObjectProperty<RequirementCategory> category =
            new SimpleObjectProperty<>(RequirementCategory.TECHNOLOGY);
    private final BooleanProperty required = new SimpleBooleanProperty(true);
    private final StringProperty text = new SimpleStringProperty("");
    private final StringProperty years = new SimpleStringProperty("");
    private final ObjectProperty<WorkArrangement> arrangement = new SimpleObjectProperty<>(WorkArrangement.NOT_STATED);
    private final StringProperty deadline = new SimpleStringProperty("");
    private final StringProperty message = new SimpleStringProperty("");
    private Job job;

    /** @param changed told the job that was corrected, to show and rescore it */
    RequirementEditor(ManageJobs manage, Consumer<JobId> changed) {
        this.manage = Objects.requireNonNull(manage, "manage");
        this.changed = Objects.requireNonNull(changed, "changed");
    }

    /** Follows the selection. What is typed is kept while the same job is shown again, as after a rescore. */
    void show(Job shown) {
        Job before = job;
        job = shown;
        boolean sameJob = before != null && shown != null && before.id().equals(shown.id());
        if (!sameJob) {
            clear();
            message.set("");
        } else if (chosen.get() != null && !shown.requirements().contains(chosen.get())) {
            clear();
        }
        if (shown != null && (!sameJob || !before.minimumYears().equals(shown.minimumYears())
                || before.arrangement() != shown.arrangement() || !before.deadline().equals(shown.deadline()))) {
            years.set(shown.minimumYears().isPresent() ? Integer.toString(shown.minimumYears().getAsInt()) : "");
            arrangement.set(shown.arrangement());
            deadline.set(shown.deadline().map(LocalDate::toString).orElse(""));
        }
    }

    private void clear() {
        chosen.set(null);
        text.set("");
    }

    /** Fills the form from a line of the match details, if it is about a requirement. */
    public void choose(DetailLine line) {
        line.requirement().ifPresent(requirement -> {
            chosen.set(requirement);
            category.set(requirement.category());
            required.set(requirement.required());
            text.set(requirement.text());
            message.set("");
        });
    }

    /** True when a requirement is chosen, so it can be changed or removed. */
    public BooleanBinding canChange() {
        return canChange;
    }

    public ObjectProperty<RequirementCategory> category() {
        return category;
    }

    public BooleanProperty required() {
        return required;
    }

    public StringProperty text() {
        return text;
    }

    /** Whole years, or empty for not stated. */
    public StringProperty years() {
        return years;
    }

    public ObjectProperty<WorkArrangement> arrangement() {
        return arrangement;
    }

    /** YYYY-MM-DD, or empty for not stated. */
    public StringProperty deadline() {
        return deadline;
    }

    public StringProperty message() {
        return message;
    }

    public void add() {
        correct(() -> manage.addRequirement(job.id(), typed(), UserEdit.fromUserAction()));
    }

    public void saveChange() {
        if (chosen.get() != null) {
            correct(() -> manage.replaceRequirement(job.id(), chosen.get(), typed(), UserEdit.fromUserAction()));
        }
    }

    public void remove() {
        if (chosen.get() != null) {
            correct(() -> manage.removeRequirement(job.id(), chosen.get(), UserEdit.fromUserAction()));
        }
    }

    /** Saves the years, work arrangement and deadline. */
    public void saveStated() {
        OptionalInt newYears;
        Optional<LocalDate> newDeadline;
        try {
            String typedYears = years.get().strip();
            newYears = typedYears.isEmpty() ? OptionalInt.empty() : OptionalInt.of(Integer.parseInt(typedYears));
            if (newYears.isPresent() && (newYears.getAsInt() < 0 || newYears.getAsInt() > Job.MAX_YEARS)) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            message.set("Enter the years as a whole number from 0 to " + Job.MAX_YEARS + ", or leave them empty");
            return;
        }
        try {
            String typedDeadline = deadline.get().strip();
            newDeadline = typedDeadline.isEmpty() ? Optional.empty() : Optional.of(LocalDate.parse(typedDeadline));
        } catch (DateTimeParseException e) {
            message.set("Enter the deadline as YYYY-MM-DD, or leave it empty");
            return;
        }
        change(() -> manage.correctStated(job.id(), arrangement.get(), newYears, newDeadline,
                UserEdit.fromUserAction()));
    }

    private JobRequirement typed() {
        return new JobRequirement(category.get(), required.get(), text.get());
    }

    private void correct(Supplier<Job> correction) {
        if (change(correction)) {
            clear();
        }
    }

    private boolean change(Supplier<Job> correction) {
        if (job == null) {
            return false;
        }
        try {
            Job corrected = correction.get();
            changed.accept(corrected.id());
            message.set(SAVED);
            return true;
        } catch (IllegalArgumentException | JobNotFoundException e) {
            message.set(e.getMessage());
            return false;
        }
    }
}
