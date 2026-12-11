package com.thesismate.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/** F4: one student's rating of one completed supervision. The score never changes; only the coordinator can hide it. */
@Entity
@Table(name = "supervisor_rating")
public class SupervisorRating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "allocation_id", nullable = false)
    private Allocation allocation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supervisor_id", nullable = false)
    private AppUser supervisor;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private AppUser student;

    @Column(nullable = false)
    private int score;

    @Column(columnDefinition = "TEXT")
    private String comment;

    @Column(nullable = false)
    private boolean hidden;

    @Column(name = "hidden_reason", columnDefinition = "TEXT")
    private String hiddenReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hidden_by")
    private AppUser hiddenBy;

    @Column(name = "hidden_at")
    private LocalDateTime hiddenAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected SupervisorRating() {
    }

    public SupervisorRating(Allocation allocation, AppUser student, int score, String comment) {
        if (score < 1 || score > 5) {
            throw new IllegalArgumentException("score must be 1 to 5");
        }
        this.allocation = allocation;
        this.supervisor = allocation.getSupervisor();
        this.student = student;
        this.score = score;
        this.comment = comment == null || comment.isBlank() ? null : comment.trim();
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    // coordinator inappropriate feedback hide kore, delete kore na
    public void hide(AppUser coordinator, String reason) {
        this.hidden = true;
        this.hiddenBy = coordinator;
        this.hiddenReason = reason.trim();
        this.hiddenAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Allocation getAllocation() { return allocation; }
    public AppUser getSupervisor() { return supervisor; }
    public AppUser getStudent() { return student; }
    public int getScore() { return score; }
    public String getComment() { return comment; }
    public boolean isHidden() { return hidden; }
    public String getHiddenReason() { return hiddenReason; }
    public AppUser getHiddenBy() { return hiddenBy; }
    public LocalDateTime getHiddenAt() { return hiddenAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
