package com.thesismate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.AnalyticsDtos.AnalyticsView;
import com.thesismate.dto.AnalyticsDtos.ApprovalRow;
import com.thesismate.dto.AnalyticsDtos.OverdueRow;
import com.thesismate.dto.AnalyticsDtos.Totals;
import com.thesismate.dto.AnalyticsDtos.TrackRow;
import com.thesismate.dto.AnalyticsDtos.UnmatchedGroup;
import com.thesismate.dto.AnalyticsDtos.WorkloadRow;
import com.thesismate.dto.ProgressSummary;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.Milestone;
import com.thesismate.model.Phase;
import com.thesismate.model.ReportStatus;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorCapacity;
import com.thesismate.model.Track;
import com.thesismate.repository.AnalyticsRepository;
import com.thesismate.repository.AnalyticsRepository.DecisionCount;
import com.thesismate.repository.AnalyticsRepository.PhaseCount;
import com.thesismate.repository.AnalyticsRepository.RequestCount;

/**
 * F20: the coordinator's numbers for one semester. Everything is calculated from the live records when it is
 * asked for; nothing is stored. The page and the PDF use the same {@link AnalyticsView}.
 * <ul>
 *   <li>Only active groups count as groups. A group is unmatched when it has no active or completed supervision.</li>
 *   <li>Approval rates divide approvals by decisions, so waiting items do not lower them.
 *       A request that expired or was withdrawn was never decided and is left out.</li>
 *   <li>Completion and overdue follow the F16 rules in ProgressCalculator.</li>
 * </ul>
 */
@Service
public class AnalyticsService {

    private final AnalyticsRepository data;
    private final MilestoneService milestones;
    private final Clock clock;

    public AnalyticsService(AnalyticsRepository data, MilestoneService milestones, Clock clock) {
        this.data = data;
        this.milestones = milestones;
        this.clock = clock;
    }

    /** Semesters that have groups or supervisor capacities, latest first. */
    @Transactional(readOnly = true)
    public List<String> semesters() {
        Set<String> all = new HashSet<>(data.groupSemesters());
        all.addAll(data.capacitySemesters());
        return all.stream().sorted(Comparator.comparingInt(AnalyticsService::semesterOrder)
                .thenComparing(Comparator.naturalOrder()).reversed()).toList();
    }

    @Transactional(readOnly = true)
    public AnalyticsView analytics(String semesterInput) {
        if (semesterInput == null || semesterInput.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a semester");
        }
        String semester = semesterInput.trim();
        LocalDateTime now = LocalDateTime.now(clock);

        List<StudentGroup> groups = data.activeGroups(semester);
        List<Long> groupIds = groups.stream().map(StudentGroup::getId).toList();
        Map<Long, ProgressSummary> progress = milestones.progressOf(groupIds);
        Map<Long, List<String>> names = data.activeMembers(semester).stream().collect(Collectors.groupingBy(
                m -> m.getGroup().getId(), Collectors.mapping(m -> m.getMember().getFullName(), Collectors.toList())));
        List<Allocation> allocations = data.allocations(semester);
        Set<Long> matched = allocations.stream()
                .filter(a -> a.getStatus() == Allocation.Status.ACTIVE || a.getStatus() == Allocation.Status.COMPLETED)
                .map(a -> a.getGroup().getId()).collect(Collectors.toSet());
        List<SupervisionRequest> open = data.openRequests(semester, now);
        List<OverdueRow> overdue = overdue(data.overdueMilestones(semester, now.toLocalDate()), now.toLocalDate());

        List<UnmatchedGroup> unmatched = groups.stream().filter(g -> !matched.contains(g.getId()))
                .map(g -> new UnmatchedGroup(g.getId(), g.getTrack(), names.getOrDefault(g.getId(), List.of()),
                        g.getCreatedAt().toLocalDate(),
                        (int) open.stream().filter(r -> r.getGroup().getId().equals(g.getId())).count()))
                .toList();
        Totals totals = new Totals(groups.size(), names.values().stream().mapToInt(List::size).sum(), unmatched.size(),
                overdue.size(), averageCompletion(groups, progress));
        return new AnalyticsView(semester, now, totals, workload(data.capacities(semester), allocations), unmatched,
                approvals(semester, open.size()), tracks(semester, groups, matched, progress), overdue);
    }

    // ---------- sections ----------

    /** Every supervisor with a capacity or a group in the semester, the fullest first. */
    private List<WorkloadRow> workload(List<SupervisorCapacity> capacities, List<Allocation> allocations) {
        Map<Long, String> people = new HashMap<>();
        Map<Long, Integer> capacity = new HashMap<>();
        for (SupervisorCapacity c : capacities) {
            AppUser u = c.getProfile().getUser();
            people.put(u.getId(), u.getFullName());
            capacity.put(u.getId(), c.getCapacity());
        }
        Map<Long, Integer> used = new HashMap<>();
        Map<Long, Integer> completed = new HashMap<>();
        for (Allocation a : allocations) {
            AppUser u = a.getSupervisor();
            if (a.getStatus() == Allocation.Status.ACTIVE) {
                used.merge(u.getId(), 1, Integer::sum);
            } else if (a.getStatus() == Allocation.Status.COMPLETED) {
                completed.merge(u.getId(), 1, Integer::sum);
            } else {
                continue;
            }
            people.put(u.getId(), u.getFullName());
        }
        List<WorkloadRow> rows = new ArrayList<>();
        people.forEach((id, name) -> {
            int max = capacity.getOrDefault(id, 0);
            int now = used.getOrDefault(id, 0);
            rows.add(new WorkloadRow(id, name, max, now, completed.getOrDefault(id, 0), rate(now, max)));
        });
        rows.sort(Comparator.comparing((WorkloadRow r) -> r.usedPercent() == null ? -1 : r.usedPercent()).reversed()
                .thenComparing(WorkloadRow::supervisorName));
        return rows;
    }

    private List<ApprovalRow> approvals(String semester, int openRequests) {
        Map<SupervisionRequest.Status, Integer> requests = data.requestCounts(semester).stream()
                .collect(Collectors.toMap(RequestCount::status, r -> r.total().intValue()));
        List<DecisionCount> decisions = data.decisionCounts(semester);
        return List.of(
                approvalRow("Supervision requests", requests.getOrDefault(SupervisionRequest.Status.ACCEPTED, 0),
                        requests.getOrDefault(SupervisionRequest.Status.REJECTED, 0), openRequests),
                reportRow("Reports: supervisor decision", decisions, ReportStatus.SUBMITTED,
                        ReportStatus.SUPERVISOR_APPROVED, semester),
                reportRow("Reports: committee decision", decisions, ReportStatus.SUPERVISOR_APPROVED,
                        ReportStatus.COMMITTEE_APPROVED, semester));
    }

    /** A decision either approves the report at this level, or sends it back or rejects it. */
    private ApprovalRow reportRow(String label, List<DecisionCount> decisions, ReportStatus from, ReportStatus approval,
                                  String semester) {
        int approved = 0;
        int declined = 0;
        for (DecisionCount d : decisions) {
            if (d.from() == from) {
                if (d.to() == approval) {
                    approved += d.total().intValue();
                } else {
                    declined += d.total().intValue();
                }
            }
        }
        return approvalRow(label, approved, declined, (int) data.reportsWithStatus(semester, from));
    }

    private static ApprovalRow approvalRow(String label, int approved, int declined, int waiting) {
        return new ApprovalRow(label, approved, declined, waiting, rate(approved, approved + declined));
    }

    private List<TrackRow> tracks(String semester, List<StudentGroup> groups, Set<Long> matched,
                                  Map<Long, ProgressSummary> progress) {
        List<PhaseCount> passed = data.passedPhases(semester);
        List<TrackRow> rows = new ArrayList<>();
        for (Track track : Track.values()) {
            List<StudentGroup> mine = groups.stream().filter(g -> g.getTrack() == track).toList();
            List<ProgressSummary> p = mine.stream().map(g -> progress.get(g.getId())).toList();
            rows.add(new TrackRow(track, mine.size(), (int) mine.stream().filter(g -> matched.contains(g.getId())).count(),
                    averageCompletion(mine, progress), p.stream().mapToInt(ProgressSummary::overdueMilestones).sum(),
                    p.stream().mapToInt(ProgressSummary::overdueTasks).sum(), passed(passed, track, Phase.PRE_THESIS_1),
                    passed(passed, track, Phase.PRE_THESIS_2), passed(passed, track, Phase.FINAL)));
        }
        return rows;
    }

    private static int passed(List<PhaseCount> counts, Track track, Phase phase) {
        return counts.stream().filter(c -> c.track() == track && c.phase() == phase)
                .mapToInt(c -> c.total().intValue()).sum();
    }

    private static List<OverdueRow> overdue(List<Milestone> late, LocalDate today) {
        return late.stream().map(m -> new OverdueRow(m.getGroup().getId(), m.getGroup().getTrack(), m.getTitle(),
                m.getDueDate(), ChronoUnit.DAYS.between(m.getDueDate(), today))).toList();
    }

    // ---------- helpers ----------

    private static Integer averageCompletion(Collection<StudentGroup> groups, Map<Long, ProgressSummary> progress) {
        return groups.isEmpty() ? null : (int) Math.round(groups.stream()
                .mapToInt(g -> progress.get(g.getId()).completionPercent()).average().orElse(0));
    }

    private static Integer rate(int part, int whole) {
        return whole <= 0 ? null : ProgressCalculator.percent(part, whole);
    }

    /** "Fall 2026" comes after "Summer 2026" and before "Spring 2027". Unknown formats sort first. */
    static int semesterOrder(String semester) {
        String[] parts = semester.trim().split("\\s+");
        List<String> seasons = List.of("spring", "summer", "fall");
        if (parts.length != 2 || !parts[1].matches("\\d{4}") || !seasons.contains(parts[0].toLowerCase())) {
            return -1;
        }
        return Integer.parseInt(parts[1]) * 3 + seasons.indexOf(parts[0].toLowerCase());
    }
}
