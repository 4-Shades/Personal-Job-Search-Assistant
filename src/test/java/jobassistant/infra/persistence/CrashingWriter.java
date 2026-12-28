package jobassistant.infra.persistence;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import jobassistant.domain.job.Job;
import jobassistant.domain.job.JobRequirement;
import jobassistant.domain.job.RequirementCategory;
import jobassistant.infra.vault.H2Vault;
import jobassistant.testfixtures.JobBuilder;
import jobassistant.testfixtures.VaultFixture;

/**
 * Child process for {@code CrashConsistencyIT}, killed by the test while it saves.
 *
 * <p>Arguments: the data folder and a mode. The passphrase is read from standard input.
 * {@code pause} saves one job with its requirements inside a transaction, prints
 * {@code MIDDLE} and waits without committing. {@code loop} saves jobs one transaction at a
 * time and prints {@code COMMITTED n} after each commit.
 */
public final class CrashingWriter {

    static final int REQUIREMENTS_PER_JOB = 40;

    private CrashingWriter() {
    }

    public static void main(String[] args) throws Exception {
        Path folder = Path.of(args[0]);
        String mode = args[1];
        String passphrase = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)).readLine();

        H2Vault vault = H2Vault.open(folder, passphrase.toCharArray(), VaultFixture.settings());
        JdbcTransactions transactions = new JdbcTransactions(vault.dataSource());
        JdbcJobRepository jobs = new JdbcJobRepository(transactions);

        if (mode.equals("pause")) {
            transactions.run(() -> {
                jobs.save(job(0));
                System.out.println("MIDDLE");
                System.out.flush();
                sleepForever();
            });
        } else {
            for (int n = 0; ; n++) {
                int number = n;
                transactions.run(() -> jobs.save(job(number)));
                System.out.println("COMMITTED " + n);
                System.out.flush();
            }
        }
    }

    static Job job(int number) {
        List<JobRequirement> requirements = new ArrayList<>();
        for (int i = 0; i < REQUIREMENTS_PER_JOB; i++) {
            requirements.add(JobRequirement.required(RequirementCategory.SKILL, "Skill " + number + "-" + i));
        }
        return JobBuilder.aJob().title("Job " + number).description("Synthetic job " + number + ". ".repeat(200))
                .requirements(requirements).build();
    }

    private static void sleepForever() {
        try {
            Thread.sleep(Long.MAX_VALUE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
