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

/**
 * F9: one member's confidential rating of one teammate for one milestone. Four criteria, each 1 to 5.
 * A rating is never edited or shown to anyone but through the aggregates in PeerEvaluationService.
 */
@Entity
@Table(name = "peer_rating")
public class PeerRating {

    public static final int MIN_SCORE = 1;
    public static final int MAX_SCORE = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "milestone_id", nullable = false)
    private Milestone milestone;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rater_id", nullable = false)
    private AppUser rater;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ratee_id", nullable = false)
    private AppUser ratee;

    @Column(nullable = false)
    private int contribution;

    @Column(nullable = false)
    private int reliability;

    @Column(nullable = false)
    private int communication;

    @Column(nullable = false)
    private int quality;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private LocalDateTime submittedAt;

    protected PeerRating() {
    }

    public PeerRating(Milestone milestone, AppUser rater, AppUser ratee, int contribution, int reliability,
                      int communication, int quality, LocalDateTime submittedAt) {
        if (rater.getId() != null && rater.getId().equals(ratee.getId())) {
            throw new IllegalArgumentException("A member cannot rate themselves");
        }
        this.milestone = milestone;
        this.rater = rater;
        this.ratee = ratee;
        this.contribution = check(contribution);
        this.reliability = check(reliability);
        this.communication = check(communication);
        this.quality = check(quality);
        this.submittedAt = submittedAt;
    }

    private static int check(int score) {
        if (score < MIN_SCORE || score > MAX_SCORE) {
            throw new IllegalArgumentException("A score must be between " + MIN_SCORE + " and " + MAX_SCORE);
        }
        return score;
    }

    /** The mean of the four criteria. */
    public double average() {
        return (contribution + reliability + communication + quality) / 4.0;
    }

    public Long getId() { return id; }
    public Milestone getMilestone() { return milestone; }
    public AppUser getRater() { return rater; }
    public AppUser getRatee() { return ratee; }
    public int getContribution() { return contribution; }
    public int getReliability() { return reliability; }
    public int getCommunication() { return communication; }
    public int getQuality() { return quality; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
}
