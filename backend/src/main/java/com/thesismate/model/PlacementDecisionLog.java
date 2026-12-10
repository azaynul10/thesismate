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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/** F21 audit trail: every step of a placement application, insert-only. */
@Entity
@Table(name = "placement_decision_log")
public class PlacementDecisionLog {

    public enum Action { SUBMITTED, APPROVED, REJECTED, WITHDRAWN }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private PlacementApplication application;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Action action;

    @Column(columnDefinition = "TEXT")
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false)
    private AppUser actor;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected PlacementDecisionLog() {
    }

    public PlacementDecisionLog(PlacementApplication application, Action action, String reason, AppUser actor) {
        this.application = application;
        this.action = action;
        this.reason = reason == null || reason.isBlank() ? null : reason.trim();
        this.actor = actor;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public PlacementApplication getApplication() { return application; }
    public Action getAction() { return action; }
    public String getReason() { return reason; }
    public AppUser getActor() { return actor; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
