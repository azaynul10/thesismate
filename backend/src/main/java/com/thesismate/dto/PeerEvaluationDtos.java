package com.thesismate.dto;

import java.time.LocalDate;
import java.util.List;

import com.thesismate.model.Track;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/** F9: peer contribution evaluation. */
public final class PeerEvaluationDtos {

    private PeerEvaluationDtos() {
    }

    // ---- what a member sends ----

    public record RatingInput(
            @NotNull(message = "Choose a teammate") Long rateeId,
            @NotNull(message = "Rate contribution") @Min(value = 1, message = "Scores are 1 to 5") @Max(value = 5, message = "Scores are 1 to 5") Integer contribution,
            @NotNull(message = "Rate reliability") @Min(value = 1, message = "Scores are 1 to 5") @Max(value = 5, message = "Scores are 1 to 5") Integer reliability,
            @NotNull(message = "Rate communication") @Min(value = 1, message = "Scores are 1 to 5") @Max(value = 5, message = "Scores are 1 to 5") Integer communication,
            @NotNull(message = "Rate quality of work") @Min(value = 1, message = "Scores are 1 to 5") @Max(value = 5, message = "Scores are 1 to 5") Integer quality) {
    }

    public record SubmitRequest(@NotEmpty(message = "Rate at least one teammate") List<@Valid @NotNull RatingInput> ratings) {
    }

    // ---- the member's own form ----

    public record TeammateStatus(Long userId, String fullName, String studentId, boolean rated) {
    }

    /** One milestone from the member's point of view. The member never sees any scores, only who is still open. */
    public record RoundView(
            Long milestoneId,
            String title,
            LocalDate dueDate,
            boolean completed,
            boolean open,
            boolean canRate,
            String note,
            List<TeammateStatus> teammates) {
    }

    public record PeerEvaluationView(Long groupId, int memberCount, boolean enabled, List<RoundView> rounds) {
    }

    // ---- what a supervisor sees: aggregates only ----

    /**
     * One student's result. When fewer teammates than the privacy minimum have rated, hidden is true and every
     * number is null, so one rating can never be traced back to its author.
     */
    public record StudentResult(
            Long userId,
            String fullName,
            String studentId,
            int raters,
            boolean hidden,
            Double average,
            Double contribution,
            Double reliability,
            Double communication,
            Double quality,
            boolean flagged) {
    }

    public record MilestoneResult(
            Long milestoneId,
            String title,
            LocalDate dueDate,
            int raterCount,
            int memberCount,
            List<StudentResult> students) {
    }

    public record GroupResult(
            Long groupId,
            Track track,
            String semester,
            int memberCount,
            int requiredRaters,
            int flaggedCount,
            List<StudentResult> overall,
            List<MilestoneResult> milestones) {
    }
}
