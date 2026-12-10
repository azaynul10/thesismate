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

/**
 * F23: commits of one author up to the release tag, saved when the release is published.
 * The user is set when the GitHub username matches a group member; otherwise it stays empty.
 */
@Entity
@Table(name = "release_commit_summary")
public class ReleaseCommitSummary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "release_id", nullable = false)
    private ProjectRelease release;

    @Column(name = "github_login", nullable = false, length = 100)
    private String githubLogin;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private AppUser user;

    @Column(name = "commit_count", nullable = false)
    private int commitCount;

    @Column(name = "last_commit_at")
    private LocalDateTime lastCommitAt;

    protected ReleaseCommitSummary() {
    }

    public ReleaseCommitSummary(ProjectRelease release, String githubLogin, AppUser user, int commitCount,
                                LocalDateTime lastCommitAt) {
        this.release = release;
        this.githubLogin = githubLogin;
        this.user = user;
        this.commitCount = commitCount;
        this.lastCommitAt = lastCommitAt;
    }

    public Long getId() { return id; }
    public ProjectRelease getRelease() { return release; }
    public String getGithubLogin() { return githubLogin; }
    public AppUser getUser() { return user; }
    public int getCommitCount() { return commitCount; }
    public LocalDateTime getLastCommitAt() { return lastCommitAt; }
}
