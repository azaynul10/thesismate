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

/** F24: one acceptance test case of a requirement. It cannot change once a demo has a result for it. */
@Entity
@Table(name = "acceptance_test_case")
public class AcceptanceTestCase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requirement_id", nullable = false)
    private ProjectRequirement requirement;

    @Column(nullable = false, length = 180)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String steps;

    @Column(name = "expected_result", nullable = false, columnDefinition = "TEXT")
    private String expectedResult;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private AppUser createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected AcceptanceTestCase() {
    }

    public AcceptanceTestCase(ProjectRequirement requirement, String title, String steps, String expectedResult,
                              AppUser createdBy, LocalDateTime createdAt) {
        this.requirement = requirement;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        update(title, steps, expectedResult);
    }

    public final void update(String newTitle, String newSteps, String newExpectedResult) {
        this.title = newTitle;
        this.steps = newSteps;
        this.expectedResult = newExpectedResult;
    }

    public Long getId() { return id; }
    public ProjectRequirement getRequirement() { return requirement; }
    public String getTitle() { return title; }
    public String getSteps() { return steps; }
    public String getExpectedResult() { return expectedResult; }
}
