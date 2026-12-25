package com.thesismate.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.thesismate.model.Track;

/** F20: the coordinator's analytics for one semester. Percentages are null when there is nothing to divide by. */
public final class AnalyticsDtos {

    private AnalyticsDtos() {
    }

    public record Totals(int activeGroups, int students, int unmatchedGroups, int overdueMilestones,
                         Integer averageCompletion) {
    }

    /** usedSlots counts active allocations, the same number F1 shows. */
    public record WorkloadRow(Long supervisorId, String supervisorName, int capacity, int usedSlots,
                              int completedGroups, Integer usedPercent) {
    }

    public record UnmatchedGroup(Long groupId, Track track, List<String> memberNames, LocalDate createdOn,
                                 int openRequests) {
    }

    /** ratePercent = approved / (approved + declined). Waiting items are not part of the rate. */
    public record ApprovalRow(String label, int approved, int declined, int waiting, Integer ratePercent) {
    }

    public record TrackRow(Track track, int groups, int matchedGroups, Integer averageCompletion,
                           int overdueMilestones, int overdueTasks, int passedPreThesis1, int passedPreThesis2,
                           int passedFinal) {
    }

    public record OverdueRow(Long groupId, Track track, String milestone, LocalDate dueDate, long daysOverdue) {
    }

    public record AnalyticsView(String semester, LocalDateTime generatedAt, Totals totals, List<WorkloadRow> workload,
                                List<UnmatchedGroup> unmatched, List<ApprovalRow> approvals, List<TrackRow> tracks,
                                List<OverdueRow> overdue) {
    }
}
