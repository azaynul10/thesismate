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

/** F24: a requirement of a project group, numbered R1, R2, ... inside the group. */
@Entity
@Table(name = "project_requirement")
public class ProjectRequirement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudentGroup group;

    @Column(name = "req_no", nullable = false)
    private int number;

    @Column(nullable = false, length = 300)
    private String title;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private AppUser createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected ProjectRequirement() {
    }

    public ProjectRequirement(StudentGroup group, int number, String title, AppUser createdBy, LocalDateTime createdAt) {
        this.group = group;
        this.number = number;
        this.title = title;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
    }

    public void rename(String newTitle) {
        this.title = newTitle;
    }

    public Long getId() { return id; }
    public StudentGroup getGroup() { return group; }
    public int getNumber() { return number; }
    public String getTitle() { return title; }
}
