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

/** F23: the GitHub repository of a project group; it was checked through the GitHub REST API when it was linked. */
@Entity
@Table(name = "project_repository")
public class ProjectGithubRepo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudentGroup group;

    @Column(name = "repo_url", nullable = false, length = 300)
    private String repoUrl;

    @Column(name = "owner_name", nullable = false, length = 100)
    private String ownerName;

    @Column(name = "repo_name", nullable = false, length = 100)
    private String repoName;

    @Column(name = "default_branch", nullable = false, length = 100)
    private String defaultBranch;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "linked_by", nullable = false)
    private AppUser linkedBy;

    @Column(name = "verified_at", nullable = false)
    private LocalDateTime verifiedAt;

    @Column(name = "linked_at", nullable = false)
    private LocalDateTime linkedAt;

    protected ProjectGithubRepo() {
    }

    public ProjectGithubRepo(StudentGroup group, String repoUrl, String ownerName, String repoName,
                             String defaultBranch, AppUser linkedBy, LocalDateTime verifiedAt) {
        this.group = group;
        this.repoUrl = repoUrl;
        this.ownerName = ownerName;
        this.repoName = repoName;
        this.defaultBranch = defaultBranch;
        this.linkedBy = linkedBy;
        this.verifiedAt = verifiedAt;
    }

    @PrePersist
    void onCreate() {
        if (linkedAt == null) {
            linkedAt = LocalDateTime.now();
        }
    }

    /** The group links another repository (allowed only while no release has been published). */
    public void relink(String repoUrl, String ownerName, String repoName, String defaultBranch,
                       AppUser linkedBy, LocalDateTime verifiedAt) {
        this.repoUrl = repoUrl;
        this.ownerName = ownerName;
        this.repoName = repoName;
        this.defaultBranch = defaultBranch;
        this.linkedBy = linkedBy;
        this.verifiedAt = verifiedAt;
        this.linkedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public StudentGroup getGroup() { return group; }
    public String getRepoUrl() { return repoUrl; }
    public String getOwnerName() { return ownerName; }
    public String getRepoName() { return repoName; }
    public String getDefaultBranch() { return defaultBranch; }
    public AppUser getLinkedBy() { return linkedBy; }
    public LocalDateTime getVerifiedAt() { return verifiedAt; }
    public LocalDateTime getLinkedAt() { return linkedAt; }
}
