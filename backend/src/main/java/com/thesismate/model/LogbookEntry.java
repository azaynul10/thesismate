package com.thesismate.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** F22: one weekly logbook entry of an intern. A verified entry is locked. */
@Entity
@Table(name = "logbook_entry")
public class LogbookEntry {

    public enum Status { SUBMITTED, VERIFIED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "placement_id", nullable = false)
    private PlacementApplication placement;

    @Column(name = "week_number", nullable = false)
    private int weekNumber;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String tasks;

    @Column(nullable = false)
    private int hours;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String learning;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.SUBMITTED;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private LocalDateTime submittedAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verified_via")
    private IndustryLink verifiedVia;

    protected LogbookEntry() {
    }

    public LogbookEntry(PlacementApplication placement, int weekNumber, String tasks, int hours,
                        String learning, LocalDateTime now) {
        this.placement = placement;
        this.weekNumber = weekNumber;
        this.tasks = tasks;
        this.hours = hours;
        this.learning = learning;
        this.submittedAt = now;
        this.updatedAt = now;
    }

    /** The intern edits an entry that is not verified yet. */
    public void update(String tasks, int hours, String learning, LocalDateTime now) {
        requireNotVerified();
        this.tasks = tasks;
        this.hours = hours;
        this.learning = learning;
        this.updatedAt = now;
    }

    /** The industry supervisor verifies the entry through a secure link. The entry is locked from now on. */
    public void verify(IndustryLink link, LocalDateTime now) {
        requireNotVerified();
        this.status = Status.VERIFIED;
        this.verifiedAt = now;
        this.verifiedVia = link;
        this.updatedAt = now;
    }

    private void requireNotVerified() {
        if (status == Status.VERIFIED) {
            throw new IllegalStateException("A verified entry is locked");
        }
    }

    public Long getId() { return id; }
    public PlacementApplication getPlacement() { return placement; }
    public int getWeekNumber() { return weekNumber; }
    public String getTasks() { return tasks; }
    public int getHours() { return hours; }
    public String getLearning() { return learning; }
    public Status getStatus() { return status; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public LocalDateTime getVerifiedAt() { return verifiedAt; }
    public IndustryLink getVerifiedVia() { return verifiedVia; }
}
