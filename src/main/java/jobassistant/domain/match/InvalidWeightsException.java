package jobassistant.domain.match;

/** Weights that break SRS-29: a weight is negative or not a number, or the total is not 1.00. */
public final class InvalidWeightsException extends IllegalArgumentException {

    private static final long serialVersionUID = 1L;

    private final double total;

    InvalidWeightsException(String message, double total) {
        super(message);
        this.total = total;
    }

    /** The total of the weights that were refused, so the interface can show it. */
    public double total() {
        return total;
    }
}
