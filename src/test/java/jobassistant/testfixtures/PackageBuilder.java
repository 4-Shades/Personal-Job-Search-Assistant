package jobassistant.testfixtures;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import jobassistant.domain.application.ApplicationPackage;
import jobassistant.domain.application.PackageId;
import jobassistant.domain.application.PackagedDocument;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.document.DocumentVersionId;
import jobassistant.domain.job.JobId;

/** {@code aPackage().field("expectedSalary", "40000").build()}: a synthetic resume and cover letter. */
public final class PackageBuilder {

    private final Map<String, String> fields = new TreeMap<>();
    private JobId job = JobId.random();

    private PackageBuilder() {
    }

    public static PackageBuilder aPackage() {
        return new PackageBuilder();
    }

    public static PackagedDocument document(DocumentKind kind, String text) {
        return new PackagedDocument(kind, DocumentVersionId.random(), text.getBytes(StandardCharsets.UTF_8));
    }

    public PackageBuilder job(JobId job) {
        this.job = job;
        return this;
    }

    public PackageBuilder field(String name, String value) {
        fields.put(name, value);
        return this;
    }

    public ApplicationPackage build() {
        return ApplicationPackage.prepare(PackageId.random(), job,
                Optional.of(URI.create("https://jobs.example.com/apply/1")),
                List.of(document(DocumentKind.RESUME, "Synthetic resume"), document(DocumentKind.COVER_LETTER, "Synthetic letter")),
                fields);
    }
}
