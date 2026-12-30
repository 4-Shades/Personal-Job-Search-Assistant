package jobassistant.domain.profile;

import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Who the documents are from. They are printed at the top of an exported document and never given
 * to the language model. An empty value is not entered yet.
 */
public record ContactDetails(String fullName, String email, String phone, String location) {

    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");
    private static final ContactDetails NONE = new ContactDetails("", "", "", "");

    public ContactDetails {
        fullName = oneLine(fullName, "name", 200);
        email = oneLine(email, "email", 320);
        phone = oneLine(phone, "phone number", 50);
        location = oneLine(location, "location", 200);
        if (!email.isEmpty() && !EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("Enter the email as name@example.com");
        }
    }

    public static ContactDetails none() {
        return NONE;
    }

    /** How to reach the person: the email, phone and location that are entered. */
    public List<String> reach() {
        return Stream.of(email, phone, location).filter(value -> !value.isEmpty()).toList();
    }

    private static String oneLine(String value, String what, int limit) {
        String line = value == null ? "" : value.strip().replaceAll("\\s+", " ");
        if (line.length() > limit) {
            throw new IllegalArgumentException("The " + what + " must not be longer than " + limit + " characters");
        }
        return line;
    }

    /** Without the values, which are personal (SRS-87). */
    @Override
    public String toString() {
        return "ContactDetails[" + (fullName.isEmpty() ? "no name" : "name entered") + "]";
    }
}
