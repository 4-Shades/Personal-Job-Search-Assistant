package jobassistant.domain.profile;

import java.time.YearMonth;
import java.util.Optional;

/** A certification or license (SRS-12). No expiry means it does not expire. */
public record Certification(String name, String issuer, YearMonth issued, Optional<YearMonth> expires)
        implements StructuredField {

    public Certification {
        name = FieldChecks.required(name, "certification name");
        issuer = FieldChecks.required(issuer, "issuer");
        FieldChecks.notBefore(expires, issued, "expiry", "issue date");
    }

    public static Certification of(String name, String issuer, YearMonth issued) {
        return new Certification(name, issuer, issued, Optional.empty());
    }

    public static Certification expiring(String name, String issuer, YearMonth issued, YearMonth expires) {
        return new Certification(name, issuer, issued, Optional.of(expires));
    }

    /** Whether it was issued by that month and had not expired before it. */
    public boolean isValidIn(YearMonth month) {
        return !issued.isAfter(month) && expires.filter(month::isAfter).isEmpty();
    }

    @Override
    public String kind() {
        return "certification";
    }
}
