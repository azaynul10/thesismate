package com.thesismate.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** F22 request and response shapes: logbook, industry portal, marks and weights. */
public final class InternshipDtos {

    private InternshipDtos() {
    }

    // ---- requests ----

    public record LogbookRequest(
            @NotBlank(message = "Describe the tasks you did") @Size(max = 3000, message = "Tasks must be at most 3000 characters") String tasks,
            @NotNull(message = "Enter the hours you worked") @Min(value = 1, message = "Hours must be between 1 and 80")
            @Max(value = 80, message = "Hours must be between 1 and 80") Integer hours,
            @NotBlank(message = "Describe what you learned") @Size(max = 3000, message = "Learning must be at most 3000 characters") String learning) {
    }

    public record EvaluationRequest(
            @NotNull(message = "Rate technical skills") @Min(value = 1, message = "Ratings are 1 to 5") @Max(value = 5, message = "Ratings are 1 to 5") Integer technical,
            @NotNull(message = "Rate communication") @Min(value = 1, message = "Ratings are 1 to 5") @Max(value = 5, message = "Ratings are 1 to 5") Integer communication,
            @NotNull(message = "Rate professionalism") @Min(value = 1, message = "Ratings are 1 to 5") @Max(value = 5, message = "Ratings are 1 to 5") Integer professionalism,
            @NotNull(message = "Rate initiative") @Min(value = 1, message = "Ratings are 1 to 5") @Max(value = 5, message = "Ratings are 1 to 5") Integer initiative,
            @Size(max = 2000, message = "Comment must be at most 2000 characters") String comment) {
    }

    public record MarkRequest(
            @NotNull(message = "Enter a mark") @DecimalMin(value = "0", message = "The mark is 0 to 100")
            @DecimalMax(value = "100", message = "The mark is 0 to 100") BigDecimal mark,
            @Size(max = 1000, message = "Comment must be at most 1000 characters") String comment) {
    }

    public record WeightsRequest(
            @NotNull(message = "Enter the internal supervisor weight") @Min(value = 0, message = "Weights are 0 to 100")
            @Max(value = 100, message = "Weights are 0 to 100") Integer internalWeight,
            @NotNull(message = "Enter the industry supervisor weight") @Min(value = 0, message = "Weights are 0 to 100")
            @Max(value = 100, message = "Weights are 0 to 100") Integer industryWeight) {
    }

    // ---- intern and staff logbook ----

    /** One placement week. state is UPCOMING, MISSING, SUBMITTED or VERIFIED. */
    public record WeekView(
            int weekNumber,
            LocalDate startDate,
            LocalDate endDate,
            String state,
            Long entryId,
            String tasks,
            Integer hours,
            String learning,
            LocalDateTime submittedAt,
            LocalDateTime verifiedAt,
            boolean flagged,
            boolean editable) {
    }

    public record DefenseGate(boolean open, String message) {
    }

    public record LogbookView(
            Long placementId,
            String studentName,
            String studentNumber,
            String companyName,
            String jobRole,
            LocalDate startDate,
            LocalDate endDate,
            String industrySupervisorName,
            String industrySupervisorEmailMasked,
            int totalWeeks,
            List<WeekView> weeks,
            boolean evaluationReceived,
            DefenseGate defenseGate) {
    }

    /** link is filled only for staff (internal supervisor, coordinator); the intern never gets it. */
    public record LinkIssuedView(String sentTo, LocalDateTime expiresAt, String link) {
    }

    // ---- industry portal (no login) ----

    public record PortalWeek(
            int weekNumber,
            LocalDate startDate,
            LocalDate endDate,
            String state,
            Long entryId,
            String tasks,
            Integer hours,
            String learning,
            LocalDateTime submittedAt,
            LocalDateTime verifiedAt,
            boolean canVerify) {
    }

    public record PortalView(
            String studentName,
            String companyName,
            String jobRole,
            LocalDate startDate,
            LocalDate endDate,
            String industrySupervisorName,
            LocalDateTime linkExpiresAt,
            List<PortalWeek> weeks,
            boolean evaluationReceived,
            LocalDateTime evaluationSubmittedAt,
            boolean canEvaluate,
            String evaluationNote) {
    }

    // ---- marks, weights and results ----

    public record WeightsView(int internalWeight, int industryWeight, String updatedByName, LocalDateTime updatedAt) {
    }

    /** One placement for the supervisor and committee pages. The combined mark needs both parts. */
    public record InternshipSummary(
            Long placementId,
            Long groupId,
            String studentName,
            String studentNumber,
            String companyName,
            String jobRole,
            LocalDate startDate,
            LocalDate endDate,
            int totalWeeks,
            int submittedWeeks,
            int verifiedWeeks,
            List<Integer> flaggedWeeks,
            boolean evaluationReceived,
            BigDecimal internalMark,
            String internalComment,
            BigDecimal industryMark,
            BigDecimal combinedMark,
            int internalWeight,
            int industryWeight,
            String markNote) {
    }
}
