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
import jakarta.persistence.Version;

/** F24: a scheduled demonstration of one F23 release, during which the acceptance test cases are marked. */
@Entity
@Table(name = "project_demo")
public class ProjectDemo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudentGroup group;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "release_id", nullable = false)
    private ProjectRelease release;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Phase phase;

    @Column(name = "scheduled_at", nullable = false)
    private LocalDateTime scheduledAt;

    @Column(nullable = false, length = 300)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DemoStatus status = DemoStatus.SCHEDULED;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "scheduled_by", nullable = false)
    private AppUser scheduledBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "completed_by")
    private AppUser completedBy;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected ProjectDemo() {
    }

    public ProjectDemo(ProjectRelease release, LocalDateTime scheduledAt, String location, AppUser scheduledBy,
                       LocalDateTime createdAt) {
        this.release = release;
        this.group = release.getGroup();
        this.phase = release.getPhase();
        this.scheduledAt = scheduledAt;
        this.location = location;
        this.scheduledBy = scheduledBy;
        this.createdAt = createdAt;
    }

    public void complete(AppUser by, LocalDateTime now) {
        this.status = DemoStatus.COMPLETED;
        this.completedBy = by;
        this.completedAt = now;
    }

    public void cancel() {
        this.status = DemoStatus.CANCELLED;
    }

    /** The reference of the F16 task made from a failed case of this demo. */
    public String taskRef(AcceptanceTestCase testCase) {
        return "demo-" + id + "-case-" + testCase.getId();
    }

    public Long getId() { return id; }
    public StudentGroup getGroup() { return group; }
    public ProjectRelease getRelease() { return release; }
    public Phase getPhase() { return phase; }
    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public String getLocation() { return location; }
    public DemoStatus getStatus() { return status; }
    public AppUser getScheduledBy() { return scheduledBy; }
    public AppUser getCompletedBy() { return completedBy; }
    public LocalDateTime getCompletedAt() { return completedAt; }
}
