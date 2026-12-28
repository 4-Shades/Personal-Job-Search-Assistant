package jobassistant.infra.persistence;

import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** Turns SQLException into PersistenceException, and converts times to UTC offsets. */
final class Jdbc {

    @FunctionalInterface
    interface Work<T> {
        T run() throws SQLException;
    }

    @FunctionalInterface
    interface VoidWork {
        void run() throws SQLException;
    }

    private Jdbc() {
    }

    static <T> T call(Work<T> work) {
        try {
            return work.run();
        } catch (SQLException e) {
            throw new PersistenceException("The vault could not be read or written", e);
        }
    }

    static void run(VoidWork work) {
        call(() -> {
            work.run();
            return null;
        });
    }

    static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    static Instant instant(OffsetDateTime value) {
        return value.toInstant();
    }
}
