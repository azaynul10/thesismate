package com.thesismate.model;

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

/** F18: a group's booking of one slot, and later its minutes. Rescheduling moves it to another slot. */
@Entity
@Table(name = "meeting")
public class Meeting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "slot_id", nullable = false)
    private MeetingSlot slot;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudentGroup group;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String agenda;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MeetingStatus status = MeetingStatus.BOOKED;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booked_by", nullable = false)
    private AppUser bookedBy;

    @Column(name = "booked_at", nullable = false)
    private LocalDateTime bookedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by")
    private AppUser cancelledBy;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;

    @Column(columnDefinition = "TEXT")
    private String minutes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "minutes_by")
    private AppUser minutesBy;

    @Column(name = "minutes_at")
    private LocalDateTime minutesAt;

    @OneToMany(mappedBy = "meeting", cascade = CascadeType.ALL)
    @OrderBy("id ASC")
    private List<MeetingAction> actions = new ArrayList<>();

    @Version
    @Column(nullable = false)
    private Long version;

    protected Meeting() {
    }

    public Meeting(MeetingSlot slot, StudentGroup group, String agenda, AppUser bookedBy, LocalDateTime bookedAt) {
        this.slot = slot;
        this.group = group;
        this.agenda = agenda;
        this.bookedBy = bookedBy;
        this.bookedAt = bookedAt;
    }

    public void moveTo(MeetingSlot newSlot) {
        this.slot = newSlot;
    }

    public void cancel(AppUser by, String reason, LocalDateTime now) {
        this.status = MeetingStatus.CANCELLED;
        this.cancelledBy = by;
        this.cancelReason = reason;
        this.cancelledAt = now;
    }

    public void complete(AppUser supervisor, String text, LocalDateTime now) {
        this.status = MeetingStatus.COMPLETED;
        this.minutesBy = supervisor;
        this.minutes = text;
        this.minutesAt = now;
    }

    public void addAction(MeetingAction action) {
        actions.add(action);
    }

    public Long getId() { return id; }
    public MeetingSlot getSlot() { return slot; }
    public StudentGroup getGroup() { return group; }
    public String getAgenda() { return agenda; }
    public MeetingStatus getStatus() { return status; }
    public AppUser getBookedBy() { return bookedBy; }
    public LocalDateTime getBookedAt() { return bookedAt; }
    public AppUser getCancelledBy() { return cancelledBy; }
    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public String getCancelReason() { return cancelReason; }
    public String getMinutes() { return minutes; }
    public AppUser getMinutesBy() { return minutesBy; }
    public LocalDateTime getMinutesAt() { return minutesAt; }
    public List<MeetingAction> getActions() { return actions; }
}
