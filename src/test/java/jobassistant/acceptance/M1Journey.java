package jobassistant.acceptance;

import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.stream.Stream;
import jobassistant.app.port.VaultSession;
import jobassistant.app.setup.CheckOllama;
import jobassistant.domain.document.DocumentKind;
import jobassistant.domain.source.SourceKind;
import jobassistant.infra.config.PropertiesAppConfigStore;
import jobassistant.infra.document.DocumentFileReader;
import jobassistant.infra.github.GitHubApiClient;
import jobassistant.infra.http.JdkHttpGateway;
import jobassistant.infra.index.BgeEmbeddingModel;
import jobassistant.infra.llm.OllamaDraftWriter;
import jobassistant.infra.llm.OllamaHealthCheck;
import jobassistant.infra.llm.OllamaRequirementReader;
import jobassistant.infra.llm.TechnologyDictionary;
import jobassistant.infra.vault.FileSkipNotices;
import jobassistant.infra.vault.H2Vaults;
import jobassistant.testfixtures.ExtractionReplies;
import jobassistant.testfixtures.FakeDesktop;
import jobassistant.testfixtures.ImportFixtures;
import jobassistant.testfixtures.VaultFixture;
import jobassistant.ui.AutomationAdapters;
import jobassistant.ui.document.DocumentsViewModel;
import jobassistant.ui.document.ReviewLine;
import jobassistant.ui.document.ReviewViewModel;
import jobassistant.ui.jobs.DetailLine;
import jobassistant.ui.main.MainViewModel;
import jobassistant.wiring.AnalysisAdapters;
import jobassistant.wiring.DiscoveryAdapters;
import jobassistant.wiring.MatchingAdapters;

/**
 * What a user does in M1 (SRS 4.1), from a resume file and a pasted job description to exported
 * documents. It works through the application's view models on the real vault, readers, embedding
 * model and HTTP clients; only the windows are missing. The candidate is synthetic.
 */
public final class M1Journey {

    static final String NAME = "Jordan Reyes";
    static final String EMAIL = "jordan.reyes@example.com";
    static final String PHONE = "+63 912 345 6789";

    /** What must stay on this computer: in no log, and sent to nothing but Ollama. */
    static final List<String> PRIVATE = List.of(NAME, EMAIL, "912 345 6789", ImportFixtures.PHRASE, "Acme Corp",
            "State University", "inventory tracking");

    /** Asks for a certification the candidate does not have (V2). */
    static final String POSTING = """
            Java Developer
            Requirements:
            - Java and Spring Boot
            - SQL
            - AWS Certified Developer
            - 1 year of experience
            Work setup: Hybrid. Apply by 2027-01-31.
            """;

    /** The right extraction of {@link #POSTING}, for a scripted model. */
    static final String EXTRACTION = ExtractionReplies.json("", "\"Java\", \"Spring Boot\", \"SQL\"", "",
            "\"AWS Certified Developer\"", "1", "HYBRID", "2027-01-31");

    /** What the user sees at the end, and the files. */
    record Result(String analysis, List<String> matchDetails, List<ReviewLine> resumeLines, String suggestedName,
            Path resume, Path letter) {
    }

    private final Path root;
    private final String ollama;

    /** @param root holds the vault, the configuration, the imported and the exported files */
    M1Journey(Path root, String ollama) {
        this.root = root;
        this.ollama = ollama;
    }

    Path vaultFolder() {
        return root.resolve("data");
    }

    Path imports() {
        return root.resolve("imports");
    }

    Path exports() {
        return root.resolve("exports");
    }

    /** @param feed a permitted feed to read as well, or null */
    Result run(String feed) {
        VaultSession session = new H2Vaults(VaultFixture.settings()).create(vaultFolder(),
                VaultFixture.PASSPHRASE.toCharArray());
        new PropertiesAppConfigStore(root.resolve("config")).saveDataFolder(vaultFolder());
        MainViewModel app = new MainViewModel(session, new CheckOllama(new OllamaHealthCheck()),
                new DocumentFileReader(), new GitHubApiClient(new JdkHttpGateway(), Clock.systemUTC()),
                Clock.systemDefaultZone(), DiscoveryAdapters.standard(JdkHttpGateway.withoutRedirects(), wait -> { }),
                new AnalysisAdapters(new OllamaRequirementReader(), new OllamaDraftWriter(),
                        TechnologyDictionary.knownNames(), Runnable::run),
                new MatchingAdapters(new BgeEmbeddingModel(), Runnable::run),
                new AutomationAdapters((period, task) -> () -> { }, Runnable::run, new FileSkipNotices()), new FakeDesktop().adapters(), Runnable::run, Runnable::run);
        try {
            app.ollama().address().set(ollama);
            app.start();
            require(app.ollama().ready().get(), app.ollama().summary().get());
            importResume(app);
            if (feed != null) {
                discover(app, feed);
            }
            return write(app);
        } finally {
            app.close();
        }
    }

    private void importResume(MainViewModel app) {
        app.importer().importFile(ImportFixtures.damagedPdf(imports()));
        app.importer().importFile(ImportFixtures.resumePdf(imports()));
        require(!app.evidence().rows().isEmpty(), app.importer().message().get());
        for (int i = 0; i < app.evidence().rows().size(); i++) {
            app.evidence().selected().set(app.evidence().rows().get(i));
            if (app.evidence().canConfirm().get()) {
                app.evidence().confirmSelected();
            }
        }
        for (var suggestion : List.copyOf(app.profile().suggestions())) {
            app.profile().selectedSuggestion().set(suggestion);
            app.profile().acceptSuggestion();
        }
        app.profile().fullName().set(NAME);
        app.profile().email().set(EMAIL);
        app.profile().phone().set(PHONE);
        app.profile().saveContact();
    }

    private static void discover(MainViewModel app, String feed) {
        app.sources().name().set("Permitted feed");
        app.sources().kind().set(SourceKind.RSS);
        app.sources().url().set(feed);
        app.sources().permitted().set(true);
        app.sources().add();
        app.sources().runDiscovery();
    }

    private Result write(MainViewModel app) {
        app.jobs().startPaste();
        app.jobs().title().set("Java Developer");
        app.jobs().company().set("Example Co");
        app.jobs().description().set(POSTING);
        app.jobs().savePasted();
        require(app.jobs().selected().get() != null, app.jobs().message().get());
        app.jobs().analyze();
        String analysis = app.jobs().analysisMessage().get();
        require(analysis.startsWith("Analyzed"), analysis);
        List<String> details = app.jobs().details().stream().map(DetailLine::text).toList();

        DocumentsViewModel documents = app.documents();
        documents.generate();
        open(documents, DocumentKind.RESUME);
        ReviewViewModel review = documents.review();
        require(!review.lines().isEmpty(), documents.message().get());

        // The user tries to add what the job asks for, sees the flag, and takes it back.
        ReviewLine first = review.lines().stream().filter(line -> line.claim().isPresent()).findFirst().orElseThrow();
        review.select(first);
        review.claimText().set("AWS Certified Developer who led a team of 12 engineers");
        review.save();
        require(!review.canExport().get(), "An unsupported claim must block the export");
        review.export(exports().resolve("blocked.docx"));
        review.select(review.lines().stream().filter(line -> line.check().startsWith("Not supported")).findFirst()
                .orElseThrow());
        review.removeClaim();
        review.save();
        review.export(root.resolve("missing").resolve("resume.docx"));

        Path resume = export(review, "resume.docx");
        List<ReviewLine> lines = List.copyOf(review.lines());
        String name = review.suggestedName();
        open(documents, DocumentKind.COVER_LETTER);
        return new Result(analysis, details, lines, name, resume, export(review, "letter.docx"));
    }

    private static void open(DocumentsViewModel documents, DocumentKind kind) {
        documents.selected().set(documents.versions().stream().filter(row -> row.version().kind() == kind)
                .findFirst().orElseThrow(() -> new IllegalStateException(documents.message().get())));
    }

    private Path export(ReviewViewModel review, String name) {
        Path file = exports().resolve(name);
        review.export(file);
        require(review.message().get().startsWith("Exported to"), review.checkText().get() + review.message().get());
        return file;
    }

    private static void require(boolean condition, String otherwise) {
        if (!condition) {
            throw new IllegalStateException(otherwise);
        }
    }

    /** Creates the folders a run needs. */
    M1Journey prepare() throws java.io.IOException {
        for (Path folder : Stream.of(root, imports(), exports()).toList()) {
            java.nio.file.Files.createDirectories(folder);
        }
        return this;
    }
}
