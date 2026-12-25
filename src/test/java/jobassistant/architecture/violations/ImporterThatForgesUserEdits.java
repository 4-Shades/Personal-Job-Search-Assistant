package jobassistant.architecture.violations;

import java.util.function.Supplier;
import jobassistant.domain.UserEdit;

/** Breaks the user-edit rules on purpose, so {@code ArchitectureTest} can prove they bite. */
public final class ImporterThatForgesUserEdits {

    private UserEdit kept;

    public UserEdit forge() {
        kept = UserEdit.fromUserAction();
        return kept;
    }

    public Supplier<UserEdit> forgeLater() {
        return UserEdit::fromUserAction;
    }
}
