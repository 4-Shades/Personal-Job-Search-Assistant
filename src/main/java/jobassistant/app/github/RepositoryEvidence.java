package jobassistant.app.github;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import jobassistant.app.importing.EvidenceSplitter.Candidate;
import jobassistant.app.port.RepositoryDetails;
import jobassistant.domain.evidence.EvidenceType;

/**
 * Turns a selected repository into candidate evidence: one project item naming the repository
 * with its description (or the README's first paragraph), main languages and topics, and one
 * skill item per main language. A main language has at least 5% of the code; at most five are kept.
 */
public final class RepositoryEvidence {

    /** The longest summary taken from a description or README. */
    public static final int MAX_SUMMARY = 300;

    private static final double MIN_LANGUAGE_SHARE = 0.05;
    private static final int MAX_LANGUAGES = 5;

    private RepositoryEvidence() {
    }

    public static List<Candidate> candidates(RepositoryDetails repository) {
        List<String> languages = mainLanguages(repository.languages());
        List<String> parts = new ArrayList<>();
        summary(repository).ifPresent(parts::add);
        if (!languages.isEmpty()) {
            parts.add("Languages: " + String.join(", ", languages));
        }
        if (!repository.topics().isEmpty()) {
            parts.add("Topics: " + String.join(", ", repository.topics()));
        }
        List<Candidate> candidates = new ArrayList<>();
        String name = clean(repository.name());
        candidates.add(new Candidate(EvidenceType.PROJECT, parts.isEmpty() ? name : name + ": " + String.join(". ", parts)));
        languages.forEach(language -> candidates.add(new Candidate(EvidenceType.SKILL, language)));
        return candidates;
    }

    private static List<String> mainLanguages(Map<String, Long> languages) {
        long total = languages.values().stream().mapToLong(Long::longValue).sum();
        if (total <= 0) {
            return List.of();
        }
        return languages.entrySet().stream()
                .filter(entry -> (double) entry.getValue() / total >= MIN_LANGUAGE_SHARE)
                .limit(MAX_LANGUAGES)
                .map(entry -> clean(entry.getKey()))
                .toList();
    }

    private static Optional<String> summary(RepositoryDetails repository) {
        Optional<String> text = repository.description().map(RepositoryEvidence::clean).filter(s -> !s.isEmpty())
                .or(() -> repository.readme().flatMap(RepositoryEvidence::firstParagraph));
        return text.map(RepositoryEvidence::cap).map(summary ->
                summary.endsWith(".") && !summary.endsWith("...") ? summary.substring(0, summary.length() - 1) : summary);
    }

    /** The first README paragraph with text, without headings, badges, HTML or Markdown marks. */
    private static Optional<String> firstParagraph(String readme) {
        for (String paragraph : readme.replace("\r\n", "\n").split("\n\\s*\n")) {
            StringBuilder text = new StringBuilder();
            for (String line : paragraph.split("\n")) {
                String stripped = line.strip();
                if (stripped.startsWith("#") || stripped.startsWith("<") || stripped.startsWith("```")) {
                    continue;
                }
                text.append(' ').append(stripped);
            }
            String plain = clean(text.toString()
                    .replaceAll("!\\[[^\\]]*\\]\\([^)]*\\)", "")
                    .replaceAll("\\[([^\\]]*)\\]\\([^)]*\\)", "$1")
                    .replaceAll("[*`~]|(?<![A-Za-z0-9])_|_(?![A-Za-z0-9])", ""));
            if (plain.chars().anyMatch(Character::isLetter)) {
                return Optional.of(plain);
            }
        }
        return Optional.empty();
    }

    private static String cap(String text) {
        if (text.length() <= MAX_SUMMARY) {
            return text;
        }
        int space = text.lastIndexOf(' ', MAX_SUMMARY);
        return (space > 0 ? text.substring(0, space) : text.substring(0, MAX_SUMMARY)).strip() + "...";
    }

    /** No control or format characters, single spaces (SRS-88). */
    private static String clean(String text) {
        return text.replaceAll("[\\p{Cc}\\p{Cf}]", " ").replaceAll("\\s+", " ").strip();
    }
}
