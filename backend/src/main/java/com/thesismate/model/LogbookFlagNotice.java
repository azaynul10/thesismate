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

/** F22: records that the internal supervisor was told about an unverified week, so it is flagged once. */
@Entity
@Table(name = "logbook_flag_notice")
public class LogbookFlagNotice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "placement_id", nullable = false)
    private PlacementApplication placement;

    @Column(name = "week_number", nullable = false)
    private int weekNumber;

    @Column(name = "notified_at", nullable = false)
    private LocalDateTime notifiedAt;

    protected LogbookFlagNotice() {
    }

    public LogbookFlagNotice(PlacementApplication placement, int weekNumber, LocalDateTime notifiedAt) {
        this.placement = placement;
        this.weekNumber = weekNumber;
        this.notifiedAt = notifiedAt;
    }

    public Long getId() { return id; }
    public PlacementApplication getPlacement() { return placement; }
    public int getWeekNumber() { return weekNumber; }
    public LocalDateTime getNotifiedAt() { return notifiedAt; }
}
