package jobassistant.domain.document;

import java.util.List;
import java.util.Objects;

/** The result of checking one claim. Only this package can create one. */
public final class ClaimCheck {

    private final Claim claim;
    private final List<ClaimProblem> problems;

    ClaimCheck(Claim claim, List<ClaimProblem> problems) {
        this.claim = Objects.requireNonNull(claim, "claim");
        this.problems = List.copyOf(problems);
    }

    public Claim claim() {
        return claim;
    }

    /** Empty for a supported claim. */
    public List<ClaimProblem> problems() {
        return problems;
    }

    public boolean isValid() {
        return problems.isEmpty();
    }

    @Override
    public String toString() {
        return "ClaimCheck[" + problems + "]";
    }
}
