package com.thesismate.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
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

/** F22: the internal (faculty) supervisor's mark for an intern, out of 100. */
@Entity
@Table(name = "internal_mark")
public class InternalMark {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "placement_id", nullable = false, unique = true)
    private PlacementApplication placement;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal mark;

    @Column(columnDefinition = "TEXT")
    private String comment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "entered_by", nullable = false)
    private AppUser enteredBy;

    @Column(name = "entered_at", nullable = false)
    private LocalDateTime enteredAt;

    protected InternalMark() {
    }

    public InternalMark(PlacementApplication placement, BigDecimal mark, String comment,
                        AppUser enteredBy, LocalDateTime now) {
        this.placement = placement;
        this.enteredBy = enteredBy;
        change(mark, comment, enteredBy, now);
    }

    /** The supervisor may correct the mark until the results are released. */
    public void change(BigDecimal mark, String comment, AppUser enteredBy, LocalDateTime now) {
        this.mark = mark.setScale(2, RoundingMode.HALF_UP);
        this.comment = comment == null || comment.isBlank() ? null : comment.trim();
        this.enteredBy = enteredBy;
        this.enteredAt = now;
    }

    public Long getId() { return id; }
    public PlacementApplication getPlacement() { return placement; }
    public BigDecimal getMark() { return mark; }
    public String getComment() { return comment; }
    public AppUser getEnteredBy() { return enteredBy; }
    public LocalDateTime getEnteredAt() { return enteredAt; }
}
