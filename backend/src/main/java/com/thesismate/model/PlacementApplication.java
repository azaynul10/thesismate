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
import jakarta.persistence.Table;

/** F21: an internship student's request to do the internship at one company. */
@Entity
@Table(name = "placement_application")
public class PlacementApplication {

    public enum Status { PENDING, APPROVED, REJECTED, WITHDRAWN }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private AppUser student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudentGroup group;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(name = "job_role", nullable = false, length = 150)
    private String jobRole;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "industry_supervisor_name", nullable = false, length = 150)
    private String industrySupervisorName;

    @Column(name = "industry_supervisor_title", length = 150)
    private String industrySupervisorTitle;

    @Column(name = "industry_supervisor_email", nullable = false, length = 255)
    private String industrySupervisorEmail;

    @Column(name = "industry_supervisor_phone", length = 40)
    private String industrySupervisorPhone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;

    @Column(name = "decision_reason", columnDefinition = "TEXT")
    private String decisionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    private AppUser decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "internal_supervisor_id")
    private AppUser internalSupervisor;

    @Enumerated(EnumType.STRING)
    @Column(name = "internal_role", length = 20)
    private SupervisorRole internalRole;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected PlacementApplication() {
    }

    public PlacementApplication(AppUser student, StudentGroup group, Company company, String jobRole,
                                LocalDate startDate, LocalDate endDate, String industrySupervisorName,
                                String industrySupervisorTitle, String industrySupervisorEmail,
                                String industrySupervisorPhone) {
        this.student = student;
        this.group = group;
        this.company = company;
        this.jobRole = jobRole.trim();
        this.startDate = startDate;
        this.endDate = endDate;
        this.industrySupervisorName = industrySupervisorName.trim();
        this.industrySupervisorTitle = blankToNull(industrySupervisorTitle);
        this.industrySupervisorEmail = industrySupervisorEmail.trim().toLowerCase();
        this.industrySupervisorPhone = blankToNull(industrySupervisorPhone);
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public void approve(AppUser chairperson, String reason, AppUser supervisor, SupervisorRole role) {
        decide(Status.APPROVED, chairperson, reason);
        this.internalSupervisor = supervisor;
        this.internalRole = role;
    }

    public void reject(AppUser chairperson, String reason) {
        decide(Status.REJECTED, chairperson, reason);
    }

    public void withdraw() {
        requirePending();
        this.status = Status.WITHDRAWN;
    }

    private void decide(Status newStatus, AppUser chairperson, String reason) {
        requirePending();
        this.status = newStatus;
        this.decidedBy = chairperson;
        this.decidedAt = LocalDateTime.now();
        this.decisionReason = blankToNull(reason);
    }

    private void requirePending() {
        if (status != Status.PENDING) {
            throw new IllegalStateException("Application is already " + status);
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public Long getId() { return id; }
    public AppUser getStudent() { return student; }
    public StudentGroup getGroup() { return group; }
    public Company getCompany() { return company; }
    public String getJobRole() { return jobRole; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public String getIndustrySupervisorName() { return industrySupervisorName; }
    public String getIndustrySupervisorTitle() { return industrySupervisorTitle; }
    public String getIndustrySupervisorEmail() { return industrySupervisorEmail; }
    public String getIndustrySupervisorPhone() { return industrySupervisorPhone; }
    public Status getStatus() { return status; }
    public String getDecisionReason() { return decisionReason; }
    public AppUser getDecidedBy() { return decidedBy; }
    public LocalDateTime getDecidedAt() { return decidedAt; }
    public AppUser getInternalSupervisor() { return internalSupervisor; }
    public SupervisorRole getInternalRole() { return internalRole; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
