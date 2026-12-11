package com.thesismate.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.thesismate.model.SupervisorRole;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** F4 request and response shapes. */
public final class RatingDtos {

    private RatingDtos() {
    }

    public record RateRequest(
            @NotNull(message = "Choose the supervision you are rating") Long allocationId,
            @NotNull(message = "Choose a score") @Min(value = 1, message = "Score is 1 to 5")
            @Max(value = 5, message = "Score is 1 to 5") Integer score,
            @Size(max = 1000, message = "Comment must be at most 1000 characters") String comment) {
    }

    public record HideRequest(
            @NotBlank(message = "A reason is required")
            @Size(max = 500, message = "Reason must be at most 500 characters") String reason) {
    }

    /** One supervision of the student's groups and whether it can be rated now. */
    public record RateableView(
            Long allocationId, Long supervisorId, String supervisorName, SupervisorRole role,
            String semester, boolean completed, boolean alreadyRated, boolean canRate, String note) {
    }

    /** Public summary. averageScore is null until MIN_RATINGS visible ratings exist; comments are anonymous. */
    public record SummaryView(
            Long supervisorId, String supervisorName, long ratingCount, Double averageScore,
            int minimumForAverage, String note, List<PublicComment> comments) {
    }

    public record PublicComment(int score, String comment, LocalDateTime createdAt) {
    }

    /** Coordinator moderation row, including who wrote it and whether it is hidden. */
    public record ModerationView(
            Long id, Long supervisorId, String supervisorName, Long studentId, String studentName,
            int score, String comment, boolean hidden, String hiddenReason, String hiddenByName,
            LocalDateTime createdAt) {
    }
}
