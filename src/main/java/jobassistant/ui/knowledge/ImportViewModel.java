package jobassistant.ui.knowledge;

import java.nio.file.Path;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import jobassistant.app.importing.ImportDocument;
import jobassistant.app.importing.ImportResult;
import jobassistant.ui.Async;

/** The import action (SRS-7). Reading and splitting run in the background. */
public final class ImportViewModel {

    private final ImportDocument importer;
    private final Executor background;
    private final Executor fx;
    private final Consumer<ImportResult.Imported> onImported;
    private final BooleanProperty importing = new SimpleBooleanProperty();
    private final StringProperty message = new SimpleStringProperty("");

    /** @param onImported runs on the JavaFX thread after a successful import */
    public ImportViewModel(ImportDocument importer, Executor background, Executor fx,
            Consumer<ImportResult.Imported> onImported) {
        this.importer = Objects.requireNonNull(importer, "importer");
        this.background = Objects.requireNonNull(background, "background");
        this.fx = Objects.requireNonNull(fx, "fx");
        this.onImported = Objects.requireNonNull(onImported, "onImported");
    }

    public BooleanProperty importing() {
        return importing;
    }

    public StringProperty message() {
        return message;
    }

    public void importFile(Path file) {
        Objects.requireNonNull(file, "file");
        importing.set(true);
        message.set("Importing " + file.getFileName() + "...");
        Async.run(background, fx, () -> importer.importFile(file), result -> {
            importing.set(false);
            switch (result) {
                case ImportResult.Imported imported -> {
                    message.set(describe(imported));
                    onImported.accept(imported);
                }
                case ImportResult.Rejected rejected -> message.set(rejected.reason());
            }
        }, failure -> {
            importing.set(false);
            message.set("The import failed: " + failure.getMessage());
        });
    }

    static String describe(ImportResult.Imported result) {
        int added = result.added().size();
        if (added == 0) {
            return result.alreadyPresent() == 0
                    ? "No evidence items were found in " + result.fileName() + "."
                    : "Nothing new in " + result.fileName() + ": its " + count(result.alreadyPresent(), "item")
                            + " " + (result.alreadyPresent() == 1 ? "is" : "are") + " already in the knowledge base.";
        }
        StringBuilder text = new StringBuilder("Imported " + result.fileName() + ": " + count(added, "item")
                + " added as Inferred. Review them and confirm the ones that are true.");
        if (result.alreadyPresent() > 0) {
            text.append(' ').append(count(result.alreadyPresent(), "item")).append(' ')
                    .append(result.alreadyPresent() == 1 ? "was" : "were").append(" already in the knowledge base.");
        }
        int suggestions = result.suggestions().size();
        if (suggestions > 0) {
            text.append(' ').append(count(suggestions, "profile suggestion")).append(' ')
                    .append(suggestions == 1 ? "is" : "are").append(" waiting in the Profile tab.");
        }
        return text.toString();
    }

    private static String count(int n, String noun) {
        return n + " " + noun + (n == 1 ? "" : "s");
    }
}
