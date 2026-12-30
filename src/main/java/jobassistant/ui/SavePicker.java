package jobassistant.ui;

import java.io.File;
import java.nio.file.Path;
import java.util.Optional;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/** Asks the user where to save a file. Tests replace the native dialog, which TestFX cannot drive. */
@FunctionalInterface
public interface SavePicker {

    Optional<Path> pick(Window owner, String suggestedName);

    /** The system dialog for DOCX files (SRS-42). It asks before an existing file is replaced. */
    static SavePicker docxDialog() {
        return (owner, suggestedName) -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Export to DOCX");
            chooser.setInitialFileName(suggestedName);
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("DOCX files", "*.docx"));
            File chosen = chooser.showSaveDialog(owner);
            return Optional.ofNullable(chosen).map(File::toPath);
        };
    }
}
