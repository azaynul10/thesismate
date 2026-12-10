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

/**
 * F8: a group asks to replace one of its supervisors with another. The proposed supervisor agrees first,
 * then the coordinator decides. The transfer itself happens in SupervisionChangeService.
 */
@Entity
@Table(name = "supervision_change_request")
public class SupervisionChangeRequest {

    public enum Status {
        PENDING_SUPERVISOR, PENDING_COORDINATOR, APPROVED,
        REJECTED_BY_SUPERVISOR, REJECTED_BY_COORDINATOR, WITHDRAWN;

        public boolean isOpen() {
            return this == PENDING_SUPERVISOR || this == PENDING_COORDINATOR;
        }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudentGroup group;

    /** The allocation the group wants to move away from. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "allocation_id", nullable = false)
    private Allocation allocation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "new_supervisor_id", nullable = false)
    private AppUser newSupervisor;

    @Enumerated(EnumType.STRING)
    @Column(name = "supervisor_role", nullable = false, length = 20)
    private SupervisorRole supervisorRole;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Status status = Status.PENDING_SUPERVISOR;

    @Column(name = "supervisor_response_reason", columnDefinition = "TEXT")
    private String supervisorResponseReason;

    @Column(name = "coordinator_decision_reason", columnDefinition = "TEXT")
    private String coordinatorDecisionReason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requested_by", nullable = false)
    private AppUser requestedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    private AppUser decidedBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "supervisor_responded_at")
    private LocalDateTime supervisorRespondedAt;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    protected SupervisionChangeRequest() {
    }

    public SupervisionChangeRequest(StudentGroup group, Allocation allocation, AppUser newSupervisor,
                                    String reason, AppUser requestedBy) {
        this.group = group;
        this.allocation = allocation;
        this.newSupervisor = newSupervisor;
        this.supervisorRole = allocation.getSupervisorRole();
        this.reason = reason;
        this.requestedBy = requestedBy;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    /** The proposed supervisor agrees; the request now waits for the coordinator. */
    public void supervisorAccept() {
        require(Status.PENDING_SUPERVISOR);
        this.status = Status.PENDING_COORDINATOR;
        this.supervisorRespondedAt = LocalDateTime.now();
    }

    public void supervisorReject(String reason) {
        require(Status.PENDING_SUPERVISOR);
        this.status = Status.REJECTED_BY_SUPERVISOR;
        this.supervisorResponseReason = reason == null ? null : reason.trim();
        this.supervisorRespondedAt = LocalDateTime.now();
        this.closedAt = this.supervisorRespondedAt;
    }

    public void approve(AppUser coordinator) {
        require(Status.PENDING_COORDINATOR);
        this.status = Status.APPROVED;
        this.decidedBy = coordinator;
        this.closedAt = LocalDateTime.now();
    }

    public void coordinatorReject(AppUser coordinator, String reason) {
        require(Status.PENDING_COORDINATOR);
        this.status = Status.REJECTED_BY_COORDINATOR;
        this.decidedBy = coordinator;
        this.coordinatorDecisionReason = reason == null ? null : reason.trim();
        this.closedAt = LocalDateTime.now();
    }

    public void withdraw() {
        if (!status.isOpen()) {
            throw new IllegalStateException("Change request is already " + status);
        }
        this.status = Status.WITHDRAWN;
        this.closedAt = LocalDateTime.now();
    }

    private void require(Status expected) {
        if (status != expected) {
            throw new IllegalStateException("Change request is " + status + ", expected " + expected);
        }
    }

    public Long getId() { return id; }
    public StudentGroup getGroup() { return group; }
    public Allocation getAllocation() { return allocation; }
    public AppUser getNewSupervisor() { return newSupervisor; }
    public SupervisorRole getSupervisorRole() { return supervisorRole; }
    public String getReason() { return reason; }
    public Status getStatus() { return status; }
    public String getSupervisorResponseReason() { return supervisorResponseReason; }
    public String getCoordinatorDecisionReason() { return coordinatorDecisionReason; }
    public AppUser getRequestedBy() { return requestedBy; }
    public AppUser getDecidedBy() { return decidedBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getSupervisorRespondedAt() { return supervisorRespondedAt; }
    public LocalDateTime getClosedAt() { return closedAt; }
}