package com.thesismate.model;

/** F10: the kinds of event a user can be notified about, and can switch off. */
public enum NotificationType {
    SUPERVISION_REQUEST("Supervision requests"),
    SUPERVISION_DECISION("Supervision decisions"),
    SUPERVISION_CHANGE("Supervisor changes"),
    REVISION("Revision requests and report reviews"),
    MEETING("Meetings"),
    DEADLINE("Deadlines and reminders"),
    PLACEMENT("Placement updates"),
    EVALUATION("Evaluation updates"),
    TASK("Task assignments"),
    MILESTONE("Milestones"),
    WEEKLY_REPORT("Weekly reports");

    private final String label;

    NotificationType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}