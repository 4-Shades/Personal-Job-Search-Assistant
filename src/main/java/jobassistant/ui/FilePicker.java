package jobassistant.ui;

import java.io.File;
import java.nio.file.Path;
import java.util.Optional;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/** Asks the user for a file. Tests replace the native dialog, which TestFX cannot drive. */
@FunctionalInterface
public interface FilePicker {

    Optional<Path> pick(Window owner);

    /** The system dialog, showing PDF and DOCX files (SRS-7). */
    static FilePicker importDialog() {
        return owner -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Import a resume or OJT report");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF and DOCX files", "*.pdf", "*.docx"));
            File chosen = chooser.showOpenDialog(owner);
            return Optional.ofNullable(chosen).map(File::toPath);
        };
    }
}
