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

/** F12: a supervisor's review thread on one section of one report version. */
@Entity
@Table(name = "review_thread")
public class ReviewThread {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_version_id", nullable = false)
    private ReportVersion reportVersion;

    @Column(name = "section_label", nullable = false, length = 150)
    private String sectionLabel;

    @Column(name = "page_number")
    private Integer pageNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private ReviewThreadStatus status = ReviewThreadStatus.OPEN;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private AppUser createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "closed_by")
    private AppUser closedBy;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    protected ReviewThread() {
    }

    public ReviewThread(ReportVersion reportVersion, String sectionLabel, Integer pageNumber, AppUser createdBy) {
        this.reportVersion = reportVersion;
        this.sectionLabel = sectionLabel;
        this.pageNumber = pageNumber;
        this.createdBy = createdBy;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public boolean isOpen() {
        return status == ReviewThreadStatus.OPEN;
    }

    /** Closes the thread as RESOLVED or REVISION_REQUESTED. */
    public void close(ReviewThreadStatus result, AppUser by) {
        this.status = result;
        this.closedBy = by;
        this.closedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public ReportVersion getReportVersion() { return reportVersion; }
    public String getSectionLabel() { return sectionLabel; }
    public Integer getPageNumber() { return pageNumber; }
    public ReviewThreadStatus getStatus() { return status; }
    public AppUser getCreatedBy() { return createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public AppUser getClosedBy() { return closedBy; }
    public LocalDateTime getClosedAt() { return closedAt; }
}
