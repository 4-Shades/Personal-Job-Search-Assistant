package jobassistant.domain.workflow;

/**
 * The workflows of SRS 1.4, in the order in which one feeds the next. Workflow D, the application,
 * joins when it exists; sending always needs the user's approval, so it can never run by itself.
 */
public enum Workflow {
    /** Workflow A: fetch from every permitted source. */
    DISCOVERY("Job discovery"),
    /** Workflow B: read the requirements of jobs that are not analyzed yet. */
    ANALYSIS("Job analysis"),
    /** Workflow C: draft a resume and cover letter. */
    DOCUMENTS("Resumes and cover letters");

    private final String label;

    Workflow(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
