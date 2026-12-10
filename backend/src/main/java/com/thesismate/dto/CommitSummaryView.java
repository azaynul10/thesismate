package com.thesismate.dto;

import java.time.LocalDateTime;

/** F23: commits of one GitHub user up to the release tag. memberName is empty when the username matches no member. */
public record CommitSummaryView(String githubLogin, String memberName, int commitCount, LocalDateTime lastCommitAt) {
}
