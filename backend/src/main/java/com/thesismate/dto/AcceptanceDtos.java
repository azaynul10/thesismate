package com.thesismate.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.thesismate.model.DemoStatus;
import com.thesismate.model.Phase;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** F24: request and response shapes of requirements, acceptance test cases and demos. */
public final class AcceptanceDtos {

    private AcceptanceDtos() {
    }

    // ---- requests ----

    public record RequirementRequest(
            @NotBlank(message = "Describe the requirement") @Size(max = 300, message = "At most 300 characters") String title) {
    }

    public record TestCaseRequest(
            @NotBlank(message = "Give the test case a title") @Size(max = 180, message = "At most 180 characters") String title,
            @NotBlank(message = "Describe the steps") @Size(max = 4000, message = "At most 4000 characters") String steps,
            @NotBlank(message = "Describe the expected result")
            @Size(max = 2000, message = "At most 2000 characters") String expectedResult) {
    }

    public record DemoRequest(
            @NotNull(message = "Choose a phase") Phase phase,
            @NotNull(message = "Choose a time") LocalDateTime scheduledAt,
            @NotBlank(message = "Give a room or a meeting link")
            @Size(max = 300, message = "At most 300 characters") String location) {
    }

    public record MarkRequest(
            @NotNull(message = "Choose Pass or Fail") Boolean passed,
            @Size(max = 2000, message = "At most 2000 characters") String notes) {
    }

    // ---- responses ----

    /** locked: a demo already has a result for this case, so it is kept as it is. */
    public record TestCaseView(Long id, String title, String steps, String expectedResult, boolean locked) {
    }

    public record RequirementView(Long id, int number, String title, List<TestCaseView> testCases) {
    }

    /** passed is null while the case is not marked. */
    public record DemoCaseView(Long testCaseId, int requirementNumber, String requirementTitle, String title,
                               String steps, String expectedResult, Boolean passed, String notes, String markedByName) {
    }

    /** passRate (percent) is calculated when the demo is completed, otherwise null. */
    public record DemoView(Long id, Long groupId, List<String> memberNames, Phase phase, String releaseTag,
                           String releaseTitle, String releaseVideoUrl, LocalDateTime scheduledAt, String location,
                           DemoStatus status, int totalCases, int markedCases, int passedCases, Integer passRate,
                           LocalDateTime completedAt, String completedByName, boolean canMark, boolean canCancel,
                           List<DemoCaseView> cases) {
    }

    /** notice explains why the cases cannot be edited, otherwise null. */
    public record AcceptanceView(Long groupId, boolean applicable, boolean canEdit, boolean canSchedule, String notice,
                                 List<Phase> releasedPhases, List<RequirementView> requirements, List<DemoView> demos) {
    }
}
