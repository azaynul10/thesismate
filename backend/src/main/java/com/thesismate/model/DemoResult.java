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
import jakarta.persistence.Table;

/** F24: Pass or Fail of one test case at one demo. It can be corrected until the demo is completed. */
@Entity
@Table(name = "demo_result")
public class DemoResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "demo_id", nullable = false)
    private ProjectDemo demo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "test_case_id", nullable = false)
    private AcceptanceTestCase testCase;

    @Column(nullable = false)
    private boolean passed;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "marked_by", nullable = false)
    private AppUser markedBy;

    @Column(name = "marked_at", nullable = false)
    private LocalDateTime markedAt;

    protected DemoResult() {
    }

    public DemoResult(ProjectDemo demo, AcceptanceTestCase testCase) {
        this.demo = demo;
        this.testCase = testCase;
    }

    public void mark(boolean isPassed, String text, AppUser by, LocalDateTime now) {
        this.passed = isPassed;
        this.notes = text;
        this.markedBy = by;
        this.markedAt = now;
    }

    public Long getId() { return id; }
    public ProjectDemo getDemo() { return demo; }
    public AcceptanceTestCase getTestCase() { return testCase; }
    public boolean isPassed() { return passed; }
    public String getNotes() { return notes; }
    public AppUser getMarkedBy() { return markedBy; }
    public LocalDateTime getMarkedAt() { return markedAt; }
}
