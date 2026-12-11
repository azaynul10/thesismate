package com.thesismate.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * F22: the coordinator's weights for combining the internal supervisor's mark with the industry
 * evaluation. There is exactly one row (id 1) and the two weights always add up to 100.
 */
@Entity
@Table(name = "evaluation_weights")
public class EvaluationWeights {

    public static final int TOTAL = 100;

    @Id
    private Integer id = 1;

    @Column(name = "internal_weight", nullable = false)
    private int internalWeight;

    @Column(name = "industry_weight", nullable = false)
    private int industryWeight;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private AppUser updatedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected EvaluationWeights() {
    }

    public void change(int internalWeight, int industryWeight, AppUser updatedBy, LocalDateTime now) {
        if (internalWeight < 0 || industryWeight < 0 || internalWeight + industryWeight != TOTAL) {
            throw new IllegalArgumentException("The weights must add up to " + TOTAL);
        }
        this.internalWeight = internalWeight;
        this.industryWeight = industryWeight;
        this.updatedBy = updatedBy;
        this.updatedAt = now;
    }

    public Integer getId() { return id; }
    public int getInternalWeight() { return internalWeight; }
    public int getIndustryWeight() { return industryWeight; }
    public AppUser getUpdatedBy() { return updatedBy; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
