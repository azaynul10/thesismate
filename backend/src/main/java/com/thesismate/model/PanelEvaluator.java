package com.thesismate.model;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;

/** F19: one evaluator on a panel with their own scores. Once submitted nothing here changes. */
@Entity
@Table(name = "panel_evaluator")
public class PanelEvaluator {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "panel_id", nullable = false)
    private EvaluationPanel panel;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "evaluator_id", nullable = false)
    private AppUser evaluator;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    /** Is the evaluator convinced the work of this phase is complete? */
    private Boolean convinced;

    @Column(columnDefinition = "TEXT")
    private String comment;

    /** Rubric criterion key to points. */
    @ElementCollection
    @CollectionTable(name = "evaluation_score", joinColumns = @JoinColumn(name = "panel_evaluator_id"))
    @MapKeyColumn(name = "criterion_key", length = 40)
    @Column(name = "points", nullable = false)
    private Map<String, Integer> scores = new HashMap<>();

    protected PanelEvaluator() {
    }

    public PanelEvaluator(EvaluationPanel panel, AppUser evaluator) {
        this.panel = panel;
        this.evaluator = evaluator;
    }

    public void submit(Map<String, Integer> points, boolean isConvinced, String text, LocalDateTime now) {
        this.scores.putAll(points);
        this.convinced = isConvinced;
        this.comment = text;
        this.submittedAt = now;
    }

    public boolean isSubmitted() {
        return submittedAt != null;
    }

    public int total() {
        return scores.values().stream().mapToInt(Integer::intValue).sum();
    }

    public Long getId() { return id; }
    public EvaluationPanel getPanel() { return panel; }
    public AppUser getEvaluator() { return evaluator; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public Boolean getConvinced() { return convinced; }
    public String getComment() { return comment; }
    public Map<String, Integer> getScores() { return scores; }
}
