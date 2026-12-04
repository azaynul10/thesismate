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

/** F23: the GitHub username of one group member, so that commits can be matched to people. */
@Entity
@Table(name = "member_github_account")
public class MemberGithubAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private StudentGroup group;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @Column(name = "github_login", nullable = false, length = 100)
    private String githubLogin;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected MemberGithubAccount() {
    }

    public MemberGithubAccount(StudentGroup group, AppUser user, String githubLogin) {
        this.group = group;
        this.user = user;
        this.githubLogin = githubLogin;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public void changeLogin(String githubLogin) {
        this.githubLogin = githubLogin;
    }

    public Long getId() { return id; }
    public StudentGroup getGroup() { return group; }
    public AppUser getUser() { return user; }
    public String getGithubLogin() { return githubLogin; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
