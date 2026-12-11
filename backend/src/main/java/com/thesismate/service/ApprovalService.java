package com.thesismate.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.ApprovalItemView;
import com.thesismate.dto.DecisionRequest;
import com.thesismate.dto.DecisionView;
import com.thesismate.dto.DefenseApprovalView;
import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.DefenseApproval;
import com.thesismate.model.NotificationType;
import com.thesismate.model.Phase;
import com.thesismate.model.Report;
import com.thesismate.model.ReportDecision;
import com.thesismate.model.ReportStatus;
import com.thesismate.model.ReportVersion;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SubmissionWindow;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.DefenseApprovalRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.ReportDecisionRepository;
import com.thesismate.repository.ReportRepository;
import com.thesismate.repository.ReportVersionRepository;
import com.thesismate.repository.SubmissionWindowRepository;

/**
 * F13: multi-level approval of a phase report.
 *
 * State machine (every decision needs a reason and is written to the decision log):
 * SUBMITTED -> SUPERVISOR_APPROVED | REVISION_REQUIRED | REJECTED   (the allocated supervisor)
 * SUPERVISOR_APPROVED -> COMMITTEE_APPROVED | REVISION_REQUIRED | REJECTED   (coordinator or chairperson)
 * REVISION_REQUIRED -> SUBMITTED happens by a new upload (F11). COMMITTEE_APPROVED and REJECTED are final.
 * An approved version is locked and cannot be replaced.
 *
 * Final defense list: a supervisor lists the groups approved for the defense. The list is accepted only until
 * 14 days before the closing time of the FINAL submission window of the group's track and semester.
 */
@Service
public class ApprovalService {

    /** The list must be submitted at least this many days before the report deadline. */
    public static final int DEFENSE_CUTOFF_DAYS = 14;

    private static final int MAX_REASON = 1000;
    private static final DateTimeFormatter SHOWN = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Set<ReportStatus> SUPERVISOR_TARGETS =
            EnumSet.of(ReportStatus.SUPERVISOR_APPROVED, ReportStatus.REVISION_REQUIRED, ReportStatus.REJECTED);
    private static final Set<ReportStatus> COMMITTEE_TARGETS =
            EnumSet.of(ReportStatus.COMMITTEE_APPROVED, ReportStatus.REVISION_REQUIRED, ReportStatus.REJECTED);

    private final ReportRepository reports;
    private final ReportVersionRepository versions;
    private final ReportDecisionRepository decisions;
    private final DefenseApprovalRepository defenseApprovals;
    private final SubmissionWindowRepository windows;
    private final AllocationRepository allocations;
    private final GroupMemberRepository members;
    private final GroupAccessService access;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final DefenseEligibility defenseEligibility;

    public ApprovalService(ReportRepository reports, ReportVersionRepository versions,
                           ReportDecisionRepository decisions, DefenseApprovalRepository defenseApprovals,
                           SubmissionWindowRepository windows, AllocationRepository allocations,
                           GroupMemberRepository members, GroupAccessService access,
                           ApplicationEventPublisher events, Clock clock,
                           DefenseEligibility defenseEligibility) {
        this.reports = reports;
        this.versions = versions;
        this.decisions = decisions;
        this.defenseApprovals = defenseApprovals;
        this.windows = windows;
        this.allocations = allocations;
        this.members = members;
        this.access = access;
        this.events = events;
        this.clock = clock;
        this.defenseEligibility = defenseEligibility;
    }

    // ---------- decisions ----------

    @Transactional
    public DecisionView decide(Long userId, Long reportId, DecisionRequest request) {
        Report report = requireReport(reportId);
        AppUser user = access.requireUser(userId);
        StudentGroup group = report.getGroup();

        ReportStatus to = request == null ? null : request.decision();
        if (to == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a decision");
        }
        String reason = request.reason() == null ? "" : request.reason().trim();
        if (reason.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reason is required");
        }
        if (reason.length() > MAX_REASON) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The reason must be at most " + MAX_REASON + " characters");
        }

        ReportStatus from = report.getStatus();
        Set<ReportStatus> allowed;
        if (from == ReportStatus.SUBMITTED) {
            access.requireAllocatedSupervisor(userId, group.getId());
            allowed = SUPERVISOR_TARGETS;
        } else if (from == ReportStatus.SUPERVISOR_APPROVED) {
            if (!isCommittee(user)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Only the coordinator or the chairperson can decide at the committee level");
            }
            allowed = COMMITTEE_TARGETS;
        } else {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A report that is " + from + " cannot be decided on");
        }
        access.requireActive(group);
        if (!allowed.contains(to)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A " + from + " report cannot move to " + to);
        }

        ReportVersion latest = versions.findFirstByReport_IdOrderByVersionNoDesc(reportId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "This report has no uploaded version"));
        if (request.versionId() != null && !request.versionId().equals(latest.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A newer version was uploaded. Open the latest version before deciding");
        }

        report.changeStatus(to);
        reports.save(report);
        if (to == ReportStatus.SUPERVISOR_APPROVED || to == ReportStatus.COMMITTEE_APPROVED) {
            latest.lock();
            versions.save(latest);
        }
        ReportDecision logged = decisions.save(new ReportDecision(report, latest.getId(), from, to, user, reason));
        notifyGroup(group, report.getPhase(), to, reason);
        return toView(logged);
    }

    /** Supervisor: own SUBMITTED reports. Coordinator or chairperson: SUPERVISOR_APPROVED reports. */
    @Transactional(readOnly = true)
    public List<ApprovalItemView> queue(Long userId) {
        AppUser user = access.requireUser(userId);
        List<Report> found;
        if (user.getRole() == Role.SUPERVISOR) {
            Set<Long> groupIds = new LinkedHashSet<>();
            for (Allocation a : allocations.findBySupervisorIdAndStatus(userId, Allocation.Status.ACTIVE)) {
                groupIds.add(a.getGroup().getId());
            }
            found = groupIds.stream()
                    .flatMap(id -> reports.findByGroup_Id(id).stream())
                    .filter(r -> r.getStatus() == ReportStatus.SUBMITTED)
                    .toList();
        } else if (isCommittee(user)) {
            found = reports.findByStatusOrderByIdAsc(ReportStatus.SUPERVISOR_APPROVED);
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only supervisors and the committee have an approval queue");
        }
        return found.stream().map(this::toItem).toList();
    }

    /** The decision log of one report: group members, its supervisor, the coordinator and the chairperson. */
    @Transactional(readOnly = true)
    public List<DecisionView> log(Long userId, Long reportId) {
        Report report = requireReport(reportId);
        AppUser user = access.requireUser(userId);
        if (user.getRole() != Role.CHAIRPERSON) {
            access.requireReadAccess(userId, report.getGroup().getId());
        }
        return decisions.findByReport_IdOrderByDecidedAtAsc(reportId).stream().map(this::toView).toList();
    }

    // ---------- final defense list ----------

    /**
     * A supervisor submits the groups approved for the final defense. All groups are checked first; if one fails
     * (not the supervisor's group, no FINAL window, cut-off passed) nothing is saved. Groups already listed are kept.
     */
    @Transactional
    public List<DefenseApprovalView> submitDefenseList(Long userId, List<Long> groupIds) {
        AppUser user = access.requireUser(userId);
        if (user.getRole() != Role.SUPERVISOR) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only supervisors submit the defense list");
        }
        if (groupIds == null || groupIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose at least one group");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Set<Long> unique = new LinkedHashSet<>(groupIds);
        List<StudentGroup> checked = new java.util.ArrayList<>();
        for (Long groupId : unique) {
            if (groupId == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A group id is missing");
            }
            StudentGroup group = access.requireAllocatedSupervisor(userId, groupId).group();
            access.requireActive(group);
            // F22: an intern needs the industry supervisor's evaluation before the final defense
            defenseEligibility.requireReady(group);
            LocalDateTime cutoff = cutoffFor(group);
            if (now.isAfter(cutoff)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "The cut-off for the defense list passed on " + cutoff.format(SHOWN)
                                + " (14 days before the report deadline)");
            }
            checked.add(group);
        }
        for (StudentGroup group : checked) {
            if (!defenseApprovals.existsByGroup_IdAndSupervisor_Id(group.getId(), userId)) {
                defenseApprovals.save(new DefenseApproval(group, user, now));
            }
        }
        return defenseList(userId);
    }

    /** A supervisor sees the own list; the coordinator and the chairperson see all lists. */
    @Transactional(readOnly = true)
    public List<DefenseApprovalView> defenseList(Long userId) {
        AppUser user = access.requireUser(userId);
        List<DefenseApproval> found;
        if (user.getRole() == Role.SUPERVISOR) {
            found = defenseApprovals.findBySupervisor_IdOrderBySubmittedAtAsc(userId);
        } else if (isCommittee(user)) {
            found = defenseApprovals.findAllByOrderBySubmittedAtAsc();
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot see the defense list");
        }
        return found.stream().map(this::toView).toList();
    }

    // ---------- helpers ----------

    private LocalDateTime cutoffFor(StudentGroup group) {
        SubmissionWindow window = windows
                .findBySemesterAndPhaseAndTrack(group.getSemester(), Phase.FINAL, group.getTrack())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "No FINAL submission window is set for " + group.getTrack() + " " + group.getSemester()
                                + ", so the cut-off cannot be checked"));
        return window.getClosesAt().minusDays(DEFENSE_CUTOFF_DAYS);
    }

    private boolean isCommittee(AppUser user) {
        return user.getRole() == Role.COORDINATOR || user.getRole() == Role.CHAIRPERSON;
    }

    private Report requireReport(Long reportId) {
        return reports.findById(reportId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report not found"));
    }

    private void notifyGroup(StudentGroup group, Phase phase, ReportStatus to, String reason) {
        String title = "Your " + phase + " report is now " + to;
        String message = "Reason given: " + reason;
        members.findByGroupIdAndActiveTrue(group.getId()).forEach(m ->
                events.publishEvent(new NotificationRequestedEvent(m.getMember().getId(),
                        NotificationType.REVISION, title, message, "/approvals")));
    }

    private ApprovalItemView toItem(Report r) {
        ReportVersion latest = versions.findFirstByReport_IdOrderByVersionNoDesc(r.getId()).orElse(null);
        StudentGroup g = r.getGroup();
        return new ApprovalItemView(r.getId(), g.getId(), g.getTrack(), g.getSemester(), r.getPhase(),
                r.getStatus(), latest == null ? null : latest.getId(), latest == null ? null : latest.getVersionNo());
    }

    private DecisionView toView(ReportDecision d) {
        return new DecisionView(d.getId(), d.getVersionId(), d.getFromStatus(), d.getToStatus(),
                d.getDecidedBy().getFullName(), d.getReason(), d.getDecidedAt());
    }

    private DefenseApprovalView toView(DefenseApproval a) {
        StudentGroup g = a.getGroup();
        return new DefenseApprovalView(a.getId(), g.getId(), g.getTrack(), g.getSemester(),
                a.getSupervisor().getFullName(), a.getSubmittedAt());
    }
}
