package jobassistant.ui.document;

import jobassistant.domain.document.DocumentKind;

/** Names for saved documents. */
public final class FileNames {

    private FileNames() {
    }

    /** A file name such as "Resume - Backend Developer at Acme Corp.docx". */
    public static String of(DocumentKind kind, String job) {
        String name = (kind.label() + " - " + job).replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", " ").strip()
                .replaceAll("\\s+", " ");
        return (name.length() > 100 ? name.substring(0, 100).strip() : name) + ".docx";
    }
}
