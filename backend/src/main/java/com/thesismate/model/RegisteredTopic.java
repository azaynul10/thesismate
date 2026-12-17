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
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

/** F14: the research topic (title and abstract) that one group registered. One per group. */
@Entity
@Table(name = "registered_topic")
public class RegisteredTopic {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false, unique = true)
    private StudentGroup group;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "abstract_text", nullable = false, columnDefinition = "TEXT")
    private String abstractText;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registered_by", nullable = false)
    private AppUser registeredBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected RegisteredTopic() {
    }

    public RegisteredTopic(StudentGroup group, String title, String abstractText, AppUser registeredBy) {
        this.group = group;
        this.title = title;
        this.abstractText = abstractText;
        this.registeredBy = registeredBy;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    /** The group changes its registered topic (still one row per group). */
    public void update(String title, String abstractText, AppUser registeredBy) {
        this.title = title;
        this.abstractText = abstractText;
        this.registeredBy = registeredBy;
    }

    public Long getId() { return id; }
    public StudentGroup getGroup() { return group; }
    public String getTitle() { return title; }
    public String getAbstractText() { return abstractText; }
    public AppUser getRegisteredBy() { return registeredBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
