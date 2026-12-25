package com.thesismate.model;

import java.time.LocalDateTime;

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
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** F18: a time a supervisor is available for one meeting. */
@Entity
@Table(name = "meeting_slot")
public class MeetingSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supervisor_id", nullable = false)
    private AppUser supervisor;

    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @Column(name = "ends_at", nullable = false)
    private LocalDateTime endsAt;

    /** A room or an online meeting link. */
    @Column(nullable = false, length = 300)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MeetingSlotStatus status = MeetingSlotStatus.OPEN;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Version
    @Column(nullable = false)
    private Long version;

    protected MeetingSlot() {
    }

    public MeetingSlot(AppUser supervisor, LocalDateTime startsAt, LocalDateTime endsAt, String location,
                       LocalDateTime createdAt) {
        this.supervisor = supervisor;
        this.startsAt = startsAt;
        this.endsAt = endsAt;
        this.location = location;
        this.createdAt = createdAt;
    }

    public void withdraw() {
        this.status = MeetingSlotStatus.WITHDRAWN;
    }

    public Long getId() { return id; }
    public AppUser getSupervisor() { return supervisor; }
    public LocalDateTime getStartsAt() { return startsAt; }
    public LocalDateTime getEndsAt() { return endsAt; }
    public String getLocation() { return location; }
    public MeetingSlotStatus getStatus() { return status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
