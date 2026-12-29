package jobassistant.app.knowledge;

import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;
import jobassistant.app.port.EvidenceRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.UserEdit;
import jobassistant.domain.evidence.EvidenceId;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceType;

/**
 * Adding, editing, confirming and deleting evidence by hand (SRS-8 to SRS-10). Every change
 * takes a {@link UserEdit}, so only a user action can make it. Each call is one transaction.
 *
 * <p>The retrieval index is not updated from here: {@code MatchEvidence} brings it in line with the
 * vault before every retrieval (SRS-11).
 */
public final class ManageEvidence {

    private final Transactions transactions;
    private final EvidenceRepository repository;

    public ManageEvidence(Transactions transactions, EvidenceRepository repository) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.repository = Objects.requireNonNull(repository, "repository");
    }

    /** Every item, in the order it was added. */
    public List<EvidenceItem> all() {
        return transactions.inTransaction(repository::findAll);
    }

    /** A new item typed by the user: Verified, source "Entered by user" (A12). */
    public EvidenceItem add(EvidenceType type, String text, UserEdit edit) {
        EvidenceItem item = EvidenceItem.enteredByUser(type, text, edit);
        transactions.run(() -> repository.save(item));
        return item;
    }

    /** New text for the item. Its status is kept: editing does not confirm. */
    public EvidenceItem changeText(EvidenceId id, String text, UserEdit edit) {
        Objects.requireNonNull(edit, "edit");
        return change(id, item -> item.withText(text, edit));
    }

    /** The user confirms an Inferred item (SRS-10). */
    public EvidenceItem confirm(EvidenceId id, UserEdit edit) {
        Objects.requireNonNull(edit, "edit");
        return change(id, item -> item.confirm(edit));
    }

    public void delete(EvidenceId id, UserEdit edit) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(edit, "edit");
        transactions.run(() -> repository.delete(id));
    }

    private EvidenceItem change(EvidenceId id, UnaryOperator<EvidenceItem> change) {
        Objects.requireNonNull(id, "id");
        return transactions.inTransaction(() -> {
            EvidenceItem changed = change.apply(repository.findById(id).orElseThrow(EvidenceNotFoundException::new));
            repository.save(changed);
            return changed;
        });
    }
}
