package com.thesismate.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.thesismate.model.EvaluationOutcome;
import com.thesismate.model.Phase;
import com.thesismate.model.Role;
import com.thesismate.model.Track;
import com.thesismate.service.EvaluationRubrics.Criterion;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** F19: request and response shapes of evaluation panels. */
public final class EvaluationDtos {

    private EvaluationDtos() {
    }

    // ---- requests ----

    public record CreatePanelRequest(
            @NotNull(message = "Choose a group") Long groupId,
            @NotNull(message = "Choose a phase") Phase phase,
            @NotEmpty(message = "Choose the evaluators") List<@NotNull Long> evaluatorIds) {
    }

    public record EvaluatorsRequest(@NotEmpty(message = "Choose the evaluators") List<@NotNull Long> evaluatorIds) {
    }

    /** points: rubric criterion key to points. Every criterion of the rubric is required. */
    public record SubmitScoresRequest(
            @NotNull(message = "Score every criterion") Map<String, Integer> points,
            @NotNull(message = "Say whether you are convinced") Boolean convinced,
            @Size(max = 2000, message = "At most 2000 characters") String comment) {
    }

    // ---- shared pieces ----

    public record GroupView(Long id, Track track, String semester, List<String> memberNames) {
    }

    public record CriterionResult(String key, String label, int maxPoints, BigDecimal averagePoints) {
    }

    /** Only present after release. Comments are shown without the evaluators' names. */
    public record ResultView(EvaluationOutcome outcome, BigDecimal averagePercent, LocalDateTime releasedAt,
                             List<CriterionResult> criteria, List<String> comments) {
    }

    // ---- coordinator ----

    /** totalPercent and convinced stay null until the panel is released, so nobody can see scores early. */
    public record EvaluatorStatus(Long userId, String fullName, boolean submitted, Integer totalPercent, Boolean convinced) {
    }

    public record PanelView(Long id, GroupView group, Phase phase, int attempt, LocalDateTime createdAt,
                            List<EvaluatorStatus> evaluators, ResultView result) {
    }

    /** nextPhase is null when nothing can be evaluated now; note says why. */
    public record GroupOption(GroupView group, Phase nextPhase, int attempt, String note, List<Long> supervisorIds) {
    }

    public record EvaluatorOption(Long id, String fullName, Role role) {
    }

    public record CoordinatorEvaluationView(int minEvaluators, int maxEvaluators, List<GroupOption> groups,
                                            List<EvaluatorOption> evaluators, List<PanelView> panels) {
    }

    // ---- evaluator ----

    /** The evaluator's own sheet. myPoints is null until submitted; result is null until everybody submitted. */
    public record AssignmentView(Long panelId, GroupView group, Phase phase, int attempt, List<Criterion> rubric,
                                 boolean submitted, Map<String, Integer> myPoints, Boolean convinced, String comment,
                                 int submittedCount, int evaluatorCount, ResultView result) {
    }

    // ---- group and its supervisors ----

    public record GroupEvaluationView(Long panelId, GroupView group, Phase phase, int attempt,
                                      int submittedCount, int evaluatorCount, ResultView result) {
    }
}
