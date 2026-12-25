package com.thesismate.model;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** F18: one follow-up action written in the minutes. Its F16 task carries the reference {@link #taskRef()}. */
@Entity
@Table(name = "meeting_action")
public class MeetingAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meeting_id", nullable = false)
    private Meeting meeting;

    @Column(nullable = false, length = 200)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private AppUser assignee;

    @Column(name = "due_date")
    private LocalDate dueDate;

    protected MeetingAction() {
    }

    public MeetingAction(Meeting meeting, String description, AppUser assignee, LocalDate dueDate) {
        this.meeting = meeting;
        this.description = description;
        this.assignee = assignee;
        this.dueDate = dueDate;
    }

    public String taskRef() {
        return "meeting-action-" + id;
    }

    public Long getId() { return id; }
    public Meeting getMeeting() { return meeting; }
    public String getDescription() { return description; }
    public AppUser getAssignee() { return assignee; }
    public LocalDate getDueDate() { return dueDate; }
}
