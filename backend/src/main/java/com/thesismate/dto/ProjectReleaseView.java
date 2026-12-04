package com.thesismate.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.thesismate.model.Phase;

/** F23: a published release with the per-author commit counts saved at publish time. */
public record ProjectReleaseView(
        Long id,
        Phase phase,
        String tagName,
        String tagCommitSha,
        String tagUrl,
        String title,
        String releaseNotes,
        String demoVideoUrl,
        String publishedByName,
        LocalDateTime publishedAt,
        List<CommitSummaryView> commits) {
}
