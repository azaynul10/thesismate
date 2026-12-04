package com.thesismate.dto;

import java.time.LocalDateTime;

/** F23: the linked GitHub repository of a project group. */
public record ProjectRepositoryView(
        String repoUrl,
        String ownerName,
        String repoName,
        String defaultBranch,
        String linkedByName,
        LocalDateTime verifiedAt) {
}
