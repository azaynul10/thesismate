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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

/**
 * F23: the prototype release of one project group for one phase, tied to a Git tag of the linked repository.
 * Whether it is locked is not stored: it follows from the phase deadline (see ReleaseService).
 */
@Entity
@Table(name = "project_release")
public class ProjectRelease {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudentGroup group;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "repository_id", nullable = false)
    private ProjectGithubRepo repository;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Phase phase;

    @Column(name = "tag_name", nullable = false, length = 100)
    private String tagName;

    @Column(name = "tag_commit_sha", nullable = false, length = 64)
    private String tagCommitSha;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(name = "release_notes", nullable = false, columnDefinition = "TEXT")
    private String releaseNotes;

    @Column(name = "demo_video_url", nullable = false, length = 500)
    private String demoVideoUrl;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "published_by", nullable = false)
    private AppUser publishedBy;

    @Column(name = "published_at", nullable = false)
    private LocalDateTime publishedAt;

    protected ProjectRelease() {
    }

    public ProjectRelease(StudentGroup group, ProjectGithubRepo repository, Phase phase, String tagName,
                          String tagCommitSha, String title, String releaseNotes, String demoVideoUrl,
                          AppUser publishedBy) {
        this.group = group;
        this.repository = repository;
        this.phase = phase;
        this.tagName = tagName;
        this.tagCommitSha = tagCommitSha;
        this.title = title;
        this.releaseNotes = releaseNotes;
        this.demoVideoUrl = demoVideoUrl;
        this.publishedBy = publishedBy;
    }

    @PrePersist
    void onCreate() {
        if (publishedAt == null) {
            publishedAt = LocalDateTime.now();
        }
    }

    /** Edits the release before its deadline (tag, text and demo link; the phase never changes). */
    public void update(String tagName, String tagCommitSha, String title, String releaseNotes, String demoVideoUrl) {
        this.tagName = tagName;
        this.tagCommitSha = tagCommitSha;
        this.title = title;
        this.releaseNotes = releaseNotes;
        this.demoVideoUrl = demoVideoUrl;
    }

    public Long getId() { return id; }
    public StudentGroup getGroup() { return group; }
    public ProjectGithubRepo getRepository() { return repository; }
    public Phase getPhase() { return phase; }
    public String getTagName() { return tagName; }
    public String getTagCommitSha() { return tagCommitSha; }
    public String getTitle() { return title; }
    public String getReleaseNotes() { return releaseNotes; }
    public String getDemoVideoUrl() { return demoVideoUrl; }
    public AppUser getPublishedBy() { return publishedBy; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
}
