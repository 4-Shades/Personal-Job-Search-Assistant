package jobassistant.domain.document;

/** Export was refused, because the document says something that is not supported (SRS-39). */
public final class UnsupportedClaimsException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    UnsupportedClaimsException(String message) {
        super(message);
    }
}
