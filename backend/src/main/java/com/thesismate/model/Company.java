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
import jakarta.persistence.Table;

/** F21: an internship company. Only approved companies appear in the department list. */
@Entity
@Table(name = "company")
public class Company {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(length = 300)
    private String website;

    @Column(columnDefinition = "TEXT")
    private String address;

    @Column(length = 120)
    private String industry;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private boolean approved;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "proposed_by")
    private AppUser proposedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Company() {
    }

    public Company(String name, String website, String address, String industry, String description,
                   boolean approved, AppUser proposedBy) {
        this.name = name.trim();
        this.website = blankToNull(website);
        this.address = blankToNull(address);
        this.industry = blankToNull(industry);
        this.description = blankToNull(description);
        this.approved = approved;
        this.proposedBy = proposedBy;
    }

    @PrePersist
    void onCreate() {
        createdAt = LocalDateTime.now();
    }

    // chairperson placement approve korle notun company list e add hoy
    public void approve() {
        this.approved = true;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getWebsite() { return website; }
    public String getAddress() { return address; }
    public String getIndustry() { return industry; }
    public String getDescription() { return description; }
    public boolean isApproved() { return approved; }
    public AppUser getProposedBy() { return proposedBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
