package jobassistant.app.importing;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import jobassistant.app.port.DocumentContent;
import jobassistant.app.port.DocumentReader;
import jobassistant.app.port.DocumentRejectedException;
import jobassistant.app.port.DocumentStore;
import jobassistant.app.port.EvidenceRepository;
import jobassistant.app.port.ProfileRepository;
import jobassistant.app.port.Transactions;
import jobassistant.domain.evidence.EvidenceItem;
import jobassistant.domain.evidence.EvidenceSource;
import jobassistant.domain.evidence.EvidenceType;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.ProfileSuggestion;

/**
 * Imports a resume or OJT report (SRS-7): the file is kept in the vault (SRS-79), each new item
 * is saved Inferred with the file as its source (SRS-10), and employers, titles and dates are
 * returned as suggestions, never added to the profile (SRS-12). Items the knowledge base already
 * has, of the same type and text ignoring case, are skipped, so importing again adds nothing.
 */
public final class ImportDocument {

    private final Transactions transactions;
    private final DocumentReader reader;
    private final DocumentStore documents;
    private final EvidenceRepository evidence;
    private final ProfileRepository profiles;

    public ImportDocument(Transactions transactions, DocumentReader reader, DocumentStore documents,
            EvidenceRepository evidence, ProfileRepository profiles) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.reader = Objects.requireNonNull(reader, "reader");
        this.documents = Objects.requireNonNull(documents, "documents");
        this.evidence = Objects.requireNonNull(evidence, "evidence");
        this.profiles = Objects.requireNonNull(profiles, "profiles");
    }

    public ImportResult importFile(Path file) {
        Objects.requireNonNull(file, "file");
        DocumentContent content;
        try {
            content = reader.read(file);
        } catch (DocumentRejectedException e) {
            return new ImportResult.Rejected(e.getMessage());
        }
        EvidenceSplitter.Split split = EvidenceSplitter.split(content.text());
        if (!split.sectionsFound()) {
            return new ImportResult.Rejected("No sections such as Experience, Education, Projects, Skills or"
                    + " Certifications were found in " + content.fileName() + ", so nothing was imported."
                    + " Add the items by hand instead.");
        }
        EvidenceSource source = EvidenceSource.document(content.fileName());
        return transactions.inTransaction(() -> {
            documents.storeIfNew(content);
            Set<String> known = new HashSet<>();
            evidence.findAll().forEach(item -> known.add(key(item.type(), item.text())));
            List<EvidenceItem> added = new ArrayList<>();
            int alreadyPresent = 0;
            for (EvidenceSplitter.Candidate candidate : split.candidates()) {
                if (!known.add(key(candidate.type(), candidate.text()))) {
                    alreadyPresent++;
                    continue;
                }
                EvidenceItem item = EvidenceItem.derived(candidate.type(), candidate.text(), source);
                evidence.save(item);
                added.add(item);
            }
            CandidateProfile profile = profiles.load();
            List<ProfileSuggestion> suggestions = split.suggestions().stream()
                    .filter(field -> !profile.contains(field))
                    .map(field -> new ProfileSuggestion(field, source))
                    .toList();
            return new ImportResult.Imported(content.fileName(), added, alreadyPresent, suggestions);
        });
    }

    private static String key(EvidenceType type, String text) {
        return type + "|" + text.strip().toLowerCase(Locale.ROOT);
    }
}
