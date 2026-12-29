package jobassistant.infra.persistence;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import jobassistant.app.port.DocumentContent;
import jobassistant.app.port.DocumentStore;

/** Imported files in the {@code imported_document} table, inside the encrypted vault (SRS-79). */
public final class JdbcDocumentStore implements DocumentStore {

    private final JdbcTransactions transactions;
    private final Clock clock;

    public JdbcDocumentStore(JdbcTransactions transactions, Clock clock) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public boolean storeIfNew(DocumentContent document) {
        Objects.requireNonNull(document, "document");
        byte[] bytes = document.bytes();
        String sha256 = sha256(bytes);
        return Jdbc.call(() -> {
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT COUNT(*) FROM imported_document WHERE sha256 = ?")) {
                select.setString(1, sha256);
                try (ResultSet row = select.executeQuery()) {
                    row.next();
                    if (row.getLong(1) > 0) {
                        return false;
                    }
                }
            }
            try (PreparedStatement insert = transactions.connection().prepareStatement("""
                    INSERT INTO imported_document (id, file_name, media_type, sha256, size_bytes, content, imported_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """)) {
                insert.setObject(1, UUID.randomUUID());
                insert.setString(2, document.fileName());
                insert.setString(3, document.mediaType());
                insert.setString(4, sha256);
                insert.setLong(5, bytes.length);
                insert.setBytes(6, bytes);
                insert.setObject(7, Jdbc.utc(clock.instant()));
                insert.executeUpdate();
            }
            return true;
        });
    }

    @Override
    public List<String> fileNames() {
        return Jdbc.call(() -> {
            List<String> names = new ArrayList<>();
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT file_name FROM imported_document ORDER BY imported_at, id");
                    ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    names.add(rows.getString(1));
                }
            }
            return names;
        });
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is missing from this Java runtime", e);
        }
    }
}
