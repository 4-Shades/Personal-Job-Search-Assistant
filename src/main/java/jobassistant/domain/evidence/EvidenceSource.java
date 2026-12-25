package jobassistant.domain.evidence;

import java.util.Objects;

/** Where an evidence item came from (SRS-9). */
public sealed interface EvidenceSource {

    /** As shown to the user, such as {@code resume.pdf} or {@code Entered by user}. */
    String display();

    default boolean isUser() {
        return false;
    }

    static EvidenceSource enteredByUser() {
        return EnteredByUser.INSTANCE;
    }

    static EvidenceSource document(String fileName) {
        return new Document(fileName);
    }

    static EvidenceSource repository(String name) {
        return new Repository(name);
    }

    /** Typed by the user in the interface. */
    enum EnteredByUser implements EvidenceSource {
        INSTANCE;

        @Override
        public String display() {
            return "Entered by user";
        }

        @Override
        public boolean isUser() {
            return true;
        }
    }

    /** An imported PDF or DOCX file (SRS-7). */
    record Document(String fileName) implements EvidenceSource {

        public Document {
            fileName = required(fileName, "file name");
        }

        @Override
        public String display() {
            return fileName;
        }
    }

    /** A GitHub repository the user selected (SRS-5). */
    record Repository(String name) implements EvidenceSource {

        public Repository {
            name = required(name, "repository name");
        }

        @Override
        public String display() {
            return "GitHub repository " + name;
        }
    }

    private static String required(String value, String what) {
        Objects.requireNonNull(value, what);
        String stripped = value.strip();
        if (stripped.isEmpty()) {
            throw new IllegalArgumentException("The " + what + " must not be blank");
        }
        return stripped;
    }
}
