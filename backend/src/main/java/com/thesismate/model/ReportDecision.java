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

/** F13: one logged approval decision on a report, with its reason. */
@Entity
@Table(name = "report_decision")
public class ReportDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false)
    private Report report;

    @Column(name = "version_id")
    private Long versionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", nullable = false, length = 30)
    private ReportStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 30)
    private ReportStatus toStatus;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "decided_by", nullable = false)
    private AppUser decidedBy;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Column(name = "decided_at", nullable = false)
    private LocalDateTime decidedAt;

    protected ReportDecision() {
    }

    public ReportDecision(Report report, Long versionId, ReportStatus fromStatus, ReportStatus toStatus,
                          AppUser decidedBy, String reason) {
        this.report = report;
        this.versionId = versionId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.decidedBy = decidedBy;
        this.reason = reason;
    }

    @PrePersist
    void onCreate() {
        if (decidedAt == null) {
            decidedAt = LocalDateTime.now();
        }
    }

    public Long getId() { return id; }
    public Report getReport() { return report; }
    public Long getVersionId() { return versionId; }
    public ReportStatus getFromStatus() { return fromStatus; }
    public ReportStatus getToStatus() { return toStatus; }
    public AppUser getDecidedBy() { return decidedBy; }
    public String getReason() { return reason; }
    public LocalDateTime getDecidedAt() { return decidedAt; }
}
