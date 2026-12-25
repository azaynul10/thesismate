package com.thesismate.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** F19: the evaluators of one group for one phase. A phase that was not passed gets a new attempt. */
@Entity
@Table(name = "evaluation_panel")
public class EvaluationPanel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudentGroup group;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Phase phase;

    @Column(nullable = false)
    private int attempt;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private EvaluationOutcome outcome;

    @Column(name = "average_percent", precision = 5, scale = 2)
    private BigDecimal averagePercent;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private AppUser createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "released_at")
    private LocalDateTime releasedAt;

    @OneToMany(mappedBy = "panel", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    private List<PanelEvaluator> evaluators = new ArrayList<>();

    @Version
    @Column(nullable = false)
    private Long version;

    protected EvaluationPanel() {
    }

    public EvaluationPanel(StudentGroup group, Phase phase, int attempt, AppUser createdBy, LocalDateTime createdAt) {
        this.group = group;
        this.phase = phase;
        this.attempt = attempt;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public void release(EvaluationOutcome result, BigDecimal average, LocalDateTime now) {
        this.outcome = result;
        this.averagePercent = average;
        this.releasedAt = now;
    }

    public boolean isReleased() {
        return releasedAt != null;
    }

    public boolean allSubmitted() {
        return !evaluators.isEmpty() && evaluators.stream().allMatch(PanelEvaluator::isSubmitted);
    }

    public Long getId() { return id; }
    public StudentGroup getGroup() { return group; }
    public Phase getPhase() { return phase; }
    public int getAttempt() { return attempt; }
    public EvaluationOutcome getOutcome() { return outcome; }
    public BigDecimal getAveragePercent() { return averagePercent; }
    public AppUser getCreatedBy() { return createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getReleasedAt() { return releasedAt; }
    public List<PanelEvaluator> getEvaluators() { return evaluators; }
}
