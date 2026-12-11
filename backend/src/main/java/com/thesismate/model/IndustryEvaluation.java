package com.thesismate.model;

import java.math.BigDecimal;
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

/**
 * F22: the industry supervisor's final evaluation of an intern, four ratings from 1 to 5.
 * The industry mark is the average rating as a percentage of the maximum, so 4 criteria rated 5
 * give 100 and rated 3 give 60.
 */
@Entity
@Table(name = "industry_evaluation")
public class IndustryEvaluation {

    public static final int CRITERIA = 4;
    public static final int MAX_RATING = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "placement_id", nullable = false, unique = true)
    private PlacementApplication placement;

    @Column(nullable = false)
    private int technical;

    @Column(nullable = false)
    private int communication;

    @Column(nullable = false)
    private int professionalism;

    @Column(nullable = false)
    private int initiative;

    @Column(columnDefinition = "TEXT")
    private String comment;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private LocalDateTime submittedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "submitted_via")
    private IndustryLink submittedVia;

    protected IndustryEvaluation() {
    }

    public IndustryEvaluation(PlacementApplication placement, int technical, int communication,
                              int professionalism, int initiative, String comment,
                              IndustryLink submittedVia, LocalDateTime now) {
        this.placement = placement;
        this.technical = technical;
        this.communication = communication;
        this.professionalism = professionalism;
        this.initiative = initiative;
        this.comment = comment == null || comment.isBlank() ? null : comment.trim();
        this.submittedVia = submittedVia;
        this.submittedAt = now;
    }

    /** Average rating as a percentage of the maximum rating, with two decimals. */
    public BigDecimal mark() {
        int sum = technical + communication + professionalism + initiative;
        return BigDecimal.valueOf(sum * 100L)
                .divide(BigDecimal.valueOf((long) CRITERIA * MAX_RATING), 2, java.math.RoundingMode.HALF_UP);
    }

    public Long getId() { return id; }
    public PlacementApplication getPlacement() { return placement; }
    public int getTechnical() { return technical; }
    public int getCommunication() { return communication; }
    public int getProfessionalism() { return professionalism; }
    public int getInitiative() { return initiative; }
    public String getComment() { return comment; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public IndustryLink getSubmittedVia() { return submittedVia; }
}
