package jobassistant.traceability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectPackage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.platform.engine.TestTag;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;

/**
 * Lists JAVA-SRS requirements that no test is tagged with (TDD.md section 4).
 *
 * <p>Run with {@code mvn test -Ptraceability}. It discovers every test in the
 * project, collects {@code @Tag("SRS-n")} tags, prints the uncovered requirements
 * and writes {@code target/traceability-report.txt}. It never fails the build:
 * uncovered requirements are expected until their phase is done.
 */
@Tag("report")
@DisplayName("Traceability report")
class TraceabilityReportTest {

    /** Number of requirements in JAVA-SRS 0.1 (JAVA-SRS-1 to JAVA-SRS-92). */
    static final int REQUIREMENT_COUNT = 92;

    private static final Pattern SRS_TAG = Pattern.compile("SRS-(\\d+)");
    private static final Path REPORT = Path.of("target", "traceability-report.txt");

    @Test
    @DisplayName("lists requirements with no tagged test")
    void writeReport() throws IOException {
        Set<Integer> covered = coveredRequirements();
        List<Integer> uncovered = new ArrayList<>();
        for (int id = 1; id <= REQUIREMENT_COUNT; id++) {
            if (!covered.contains(id)) {
                uncovered.add(id);
            }
        }

        String report = format(covered, uncovered);
        Files.createDirectories(REPORT.getParent());
        Files.writeString(REPORT, report, StandardCharsets.UTF_8);
        System.out.println(report);

        assertThat(REPORT).exists();
    }

    private static Set<Integer> coveredRequirements() {
        var request = LauncherDiscoveryRequestBuilder.request()
                .selectors(selectPackage("jobassistant"))
                .build();
        TestPlan plan = LauncherFactory.create().discover(request);

        Set<Integer> covered = new TreeSet<>();
        for (TestIdentifier root : plan.getRoots()) {
            for (TestIdentifier test : plan.getDescendants(root)) {
                for (TestTag tag : test.getTags()) {
                    Matcher matcher = SRS_TAG.matcher(tag.getName());
                    if (matcher.matches()) {
                        int id = Integer.parseInt(matcher.group(1));
                        if (id >= 1 && id <= REQUIREMENT_COUNT) {
                            covered.add(id);
                        }
                    }
                }
            }
        }
        return covered;
    }

    private static String format(Set<Integer> covered, List<Integer> uncovered) {
        var out = new StringBuilder();
        out.append("JAVA-SRS traceability report").append(System.lineSeparator());
        out.append("Covered:   ").append(covered.size()).append(" of ").append(REQUIREMENT_COUNT)
                .append(System.lineSeparator());
        out.append("Uncovered: ").append(uncovered.size()).append(System.lineSeparator());
        if (!uncovered.isEmpty()) {
            out.append(System.lineSeparator()).append("Requirements with no tagged test:")
                    .append(System.lineSeparator());
            for (int id : uncovered) {
                out.append("  JAVA-SRS-").append(id).append(System.lineSeparator());
            }
        }
        return out.toString();
    }
}
