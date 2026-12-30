package jobassistant.infra.persistence;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import jobassistant.app.port.ProfileRepository;
import jobassistant.domain.profile.CandidateProfile;
import jobassistant.domain.profile.Certification;
import jobassistant.domain.profile.ContactDetails;
import jobassistant.domain.profile.Education;
import jobassistant.domain.profile.Employment;
import jobassistant.domain.profile.StructuredField;

/**
 * The structured profile fields in the {@code profile_*} tables. {@code sort_order} is the
 * field's place in the whole profile, so the order the user added fields is kept across kinds.
 * Months are stored as the first day of the month.
 */
public final class JdbcProfileRepository implements ProfileRepository {

    private final JdbcTransactions transactions;

    public JdbcProfileRepository(JdbcTransactions transactions) {
        this.transactions = Objects.requireNonNull(transactions, "transactions");
    }

    @Override
    public CandidateProfile load() {
        return Jdbc.call(() -> {
            List<Map.Entry<Integer, StructuredField>> fields = new ArrayList<>();
            query("SELECT sort_order, employer, title, start_month, end_month FROM profile_employment",
                    rows -> new Employment(rows.getString(2), rows.getString(3), month(rows, 4), optionalMonth(rows, 5)),
                    fields);
            query("SELECT sort_order, institution, qualification, start_month, end_month FROM profile_education",
                    rows -> new Education(rows.getString(2), rows.getString(3), month(rows, 4), optionalMonth(rows, 5)),
                    fields);
            query("SELECT sort_order, name, issuer, issued_month, expires_month FROM profile_certification",
                    rows -> new Certification(rows.getString(2), rows.getString(3), month(rows, 4), optionalMonth(rows, 5)),
                    fields);
            fields.sort(Comparator.comparing(Map.Entry::getKey));
            return CandidateProfile.restore(fields.stream().map(Map.Entry::getValue).toList());
        });
    }

    @Override
    public void save(CandidateProfile profile) {
        Objects.requireNonNull(profile, "profile");
        Jdbc.run(() -> {
            for (String table : List.of("profile_employment", "profile_education", "profile_certification")) {
                try (PreparedStatement delete = transactions.connection().prepareStatement("DELETE FROM " + table)) {
                    delete.executeUpdate();
                }
            }
            List<StructuredField> fields = profile.fields();
            for (int order = 0; order < fields.size(); order++) {
                insert(order, fields.get(order));
            }
        });
    }

    @Override
    public ContactDetails loadContact() {
        return Jdbc.call(() -> {
            try (PreparedStatement select = transactions.connection().prepareStatement(
                    "SELECT full_name, email, phone, location FROM candidate_contact");
                    ResultSet rows = select.executeQuery()) {
                return rows.next() ? new ContactDetails(rows.getString(1), rows.getString(2), rows.getString(3),
                        rows.getString(4)) : ContactDetails.none();
            }
        });
    }

    @Override
    public void saveContact(ContactDetails contact) {
        Objects.requireNonNull(contact, "contact");
        Jdbc.run(() -> {
            try (PreparedStatement merge = transactions.connection().prepareStatement("""
                    MERGE INTO candidate_contact (id, full_name, email, phone, location) KEY (id)
                    VALUES (1, ?, ?, ?, ?)
                    """)) {
                merge.setString(1, contact.fullName());
                merge.setString(2, contact.email());
                merge.setString(3, contact.phone());
                merge.setString(4, contact.location());
                merge.executeUpdate();
            }
        });
    }

    private void insert(int order, StructuredField field) throws SQLException {
        String sql = switch (field) {
            case Employment e -> "INSERT INTO profile_employment"
                    + " (id, sort_order, employer, title, start_month, end_month) VALUES (?, ?, ?, ?, ?, ?)";
            case Education e -> "INSERT INTO profile_education"
                    + " (id, sort_order, institution, qualification, start_month, end_month) VALUES (?, ?, ?, ?, ?, ?)";
            case Certification c -> "INSERT INTO profile_certification"
                    + " (id, sort_order, name, issuer, issued_month, expires_month) VALUES (?, ?, ?, ?, ?, ?)";
        };
        try (PreparedStatement insert = transactions.connection().prepareStatement(sql)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setInt(2, order);
            switch (field) {
                case Employment e -> bind(insert, e.employer(), e.title(), e.start(), e.end());
                case Education e -> bind(insert, e.institution(), e.qualification(), e.start(), e.end());
                case Certification c -> bind(insert, c.name(), c.issuer(), c.issued(), c.expires());
            }
            insert.executeUpdate();
        }
    }

    private static void bind(PreparedStatement insert, String first, String second, YearMonth from,
            Optional<YearMonth> to) throws SQLException {
        insert.setString(3, first);
        insert.setString(4, second);
        insert.setObject(5, from.atDay(1));
        insert.setObject(6, to.map(month -> month.atDay(1)).orElse(null), Types.DATE);
    }

    @FunctionalInterface
    private interface RowMapper {
        StructuredField map(ResultSet rows) throws SQLException;
    }

    private void query(String sql, RowMapper mapper, List<Map.Entry<Integer, StructuredField>> into)
            throws SQLException {
        try (PreparedStatement select = transactions.connection().prepareStatement(sql);
                ResultSet rows = select.executeQuery()) {
            while (rows.next()) {
                into.add(Map.entry(rows.getInt(1), mapper.map(rows)));
            }
        }
    }

    private static YearMonth month(ResultSet rows, int column) throws SQLException {
        return YearMonth.from(rows.getObject(column, LocalDate.class));
    }

    private static Optional<YearMonth> optionalMonth(ResultSet rows, int column) throws SQLException {
        return Optional.ofNullable(rows.getObject(column, LocalDate.class)).map(YearMonth::from);
    }
}
