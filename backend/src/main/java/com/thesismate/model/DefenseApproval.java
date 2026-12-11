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

/** F13: a group that a supervisor has approved for the final defense. */
@Entity
@Table(name = "defense_approval")
public class DefenseApproval {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudentGroup group;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "supervisor_id", nullable = false)
    private AppUser supervisor;

    @Column(name = "submitted_at", nullable = false)
    private LocalDateTime submittedAt;

    protected DefenseApproval() {
    }

    public DefenseApproval(StudentGroup group, AppUser supervisor, LocalDateTime submittedAt) {
        this.group = group;
        this.supervisor = supervisor;
        this.submittedAt = submittedAt;
    }

    public Long getId() { return id; }
    public StudentGroup getGroup() { return group; }
    public AppUser getSupervisor() { return supervisor; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
}
