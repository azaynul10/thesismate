package com.thesismate.model;

import java.time.LocalDate;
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
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** F5: a thesis topic or project idea published by a supervisor. Positions = how many groups can take it. */
@Entity
@Table(name = "topic_post")
public class TopicPost {

    public enum Status { OPEN, FILLED, CLOSED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supervisor_id", nullable = false)
    private AppUser supervisor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Track track;

    @Column(nullable = false, length = 30)
    private String semester;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "problem_statement", nullable = false, columnDefinition = "TEXT")
    private String problemStatement;

    @Column(columnDefinition = "TEXT")
    private String prerequisites;

    @Column(nullable = false)
    private int positions;

    @Column(nullable = false)
    private LocalDate deadline;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.OPEN;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    protected TopicPost() {
    }

    public TopicPost(AppUser supervisor, Track track, String semester, String title,
                     String problemStatement, String prerequisites, int positions, LocalDate deadline) {
        this.supervisor = supervisor;
        this.track = track;
        this.semester = semester;
        edit(title, problemStatement, prerequisites, positions, deadline);
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public void edit(String title, String problemStatement, String prerequisites, int positions, LocalDate deadline) {
        this.title = title.trim();
        this.problemStatement = problemStatement.trim();
        this.prerequisites = prerequisites == null || prerequisites.isBlank() ? null : prerequisites.trim();
        this.positions = positions;
        this.deadline = deadline;
    }

    // sob position bhore gele post FILLED, abar position barale OPEN e fire ashe
    public void syncFilled(long acceptedGroups) {
        if (status == Status.CLOSED) {
            return;
        }
        status = acceptedGroups >= positions ? Status.FILLED : Status.OPEN;
    }

    public void close() {
        status = Status.CLOSED;
        closedAt = LocalDateTime.now();
    }

    public boolean isPastDeadline(LocalDate today) {
        return today.isAfter(deadline);
    }

    public Long getId() { return id; }
    public AppUser getSupervisor() { return supervisor; }
    public Track getTrack() { return track; }
    public String getSemester() { return semester; }
    public String getTitle() { return title; }
    public String getProblemStatement() { return problemStatement; }
    public String getPrerequisites() { return prerequisites; }
    public int getPositions() { return positions; }
    public LocalDate getDeadline() { return deadline; }
    public Status getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public LocalDateTime getClosedAt() { return closedAt; }
}
