package ua.edu.ukma.candidai.vacancy.model;

public enum VacancyStatus {
    DRAFT,
    OPEN,
    PAUSED,
    CLOSED,
    ARCHIVED;

    // New vacancies can only start as DRAFT or OPEN; paused/terminal states require transitions.
    public boolean isInitial() {
        return this == DRAFT || this == OPEN;
    }

    public boolean canTransitionTo(VacancyStatus target) {
        // Idempotent self-transitions are allowed so repeated status updates do not fail.
        if (this == target) {
            return true;
        }
        // ARCHIVED is terminal; CLOSED can only be archived, while OPEN and PAUSED can toggle or close.
        return switch (this) {
            case DRAFT -> target == OPEN || target == ARCHIVED;
            case OPEN -> target == PAUSED || target == CLOSED || target == ARCHIVED;
            case PAUSED -> target == OPEN || target == CLOSED || target == ARCHIVED;
            case CLOSED -> target == ARCHIVED;
            case ARCHIVED -> false;
        };
    }
}
