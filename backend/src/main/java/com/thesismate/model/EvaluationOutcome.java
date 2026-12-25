package com.thesismate.model;

/** F19: the released result of a panel. PROMOTED and NOT_PROMOTED are for Pre-Thesis 1 and 2, COMPLETED for the final. */
public enum EvaluationOutcome {
    PROMOTED, NOT_PROMOTED, INCOMPLETE, COMPLETED;

    /** The group is done with this phase and moves on. Otherwise the phase is evaluated again. */
    public boolean passed() {
        return this == PROMOTED || this == COMPLETED;
    }
}
