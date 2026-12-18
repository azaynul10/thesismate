package com.thesismate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.PeerEvaluationDtos.GroupResult;
import com.thesismate.dto.PeerEvaluationDtos.MilestoneResult;
import com.thesismate.dto.PeerEvaluationDtos.PeerEvaluationView;
import com.thesismate.dto.PeerEvaluationDtos.RatingInput;
import com.thesismate.dto.PeerEvaluationDtos.RoundView;
import com.thesismate.dto.PeerEvaluationDtos.StudentResult;
import com.thesismate.dto.PeerEvaluationDtos.SubmitRequest;
import com.thesismate.dto.PeerEvaluationDtos.TeammateStatus;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Milestone;
import com.thesismate.model.MilestoneTask;
import com.thesismate.model.PeerRating;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.MilestoneRepository;
import com.thesismate.repository.MilestoneTaskRepository;
import com.thesismate.repository.PeerRatingRepository;

/**
 * F9: milestone-based peer contribution evaluation.
 * Members of a group of two or more rate each teammate once per milestone with a four-criteria rubric
 * (no self-rating, no changes afterwards). Ratings are confidential: a member only sees who is still open,
 * and an allocated supervisor only sees aggregates, hidden until enough teammates have rated, with low
 * contributors flagged. The rules are in {@link PeerEvaluationRules}.
 */
@Service
public class PeerEvaluationService {

    private final PeerRatingRepository ratings;
    private final MilestoneRepository milestones;
    private final MilestoneTaskRepository tasks;
    private final GroupMemberRepository members;
    private final AllocationRepository allocations;
    private final GroupAccessService access;
    private final Clock clock;

    public PeerEvaluationService(PeerRatingRepository ratings, MilestoneRepository milestones,
                                 MilestoneTaskRepository tasks, GroupMemberRepository members,
                                 AllocationRepository allocations, GroupAccessService access, Clock clock) {
        this.ratings = ratings;
        this.milestones = milestones;
        this.tasks = tasks;
        this.members = members;
        this.allocations = allocations;
        this.access = access;
        this.clock = clock;
    }

    // ---- the member's side ----

    @Transactional(readOnly = true)
    public PeerEvaluationView myRounds(Long userId, Long groupId) {
        access.requireMember(userId, groupId);
        List<GroupMember> active = members.findByGroupIdAndActiveTrue(groupId);
        LocalDate today = LocalDate.now(clock);
        Map<Long, List<MilestoneTask>> tasksByMilestone = tasks.findByMilestone_Group_Id(groupId).stream()
                .collect(Collectors.groupingBy(t -> t.getMilestone().getId()));
        Set<String> mine = ratings.findByMilestone_Group_IdAndRater_Id(groupId, userId).stream()
                .map(r -> key(r.getMilestone().getId(), r.getRatee().getId()))
                .collect(Collectors.toSet());
        List<RoundView> rounds = new ArrayList<>();
        for (Milestone m : milestones.findByGroup_IdOrderBySortOrderAscIdAsc(groupId)) {
            rounds.add(round(m, active, userId, tasksByMilestone.getOrDefault(m.getId(), List.of()), mine, today));
        }
        return new PeerEvaluationView(groupId, active.size(), PeerEvaluationRules.groupCanRate(active.size()), rounds);
    }

    /** Saves the member's ratings for some or all of their teammates. Returns the milestone's updated form. */
    @Transactional
    public RoundView submit(Long userId, Long milestoneId, SubmitRequest request) {
        Milestone milestone = milestones.findById(milestoneId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Milestone not found"));
        StudentGroup group = milestone.getGroup();
        GroupAccessService.Access who = access.requireMember(userId, group.getId());
        access.requireActive(group);

        List<GroupMember> active = members.findByGroupIdAndActiveTrue(group.getId());
        if (!PeerEvaluationRules.groupCanRate(active.size())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Peer evaluation needs a group of at least two members");
        }
        LocalDate today = LocalDate.now(clock);
        List<MilestoneTask> milestoneTasks = tasks.findByMilestone_Id(milestoneId);
        if (!isOpen(milestone, milestoneTasks, today)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This milestone is not open for ratings yet. It opens when all its tasks are done or its due date arrives");
        }

        Map<Long, AppUser> teammates = new HashMap<>();
        for (GroupMember m : active) {
            if (!m.getMember().getId().equals(userId)) {
                teammates.put(m.getMember().getId(), m.getMember());
            }
        }
        Set<Long> seen = new HashSet<>();
        for (RatingInput in : request.ratings()) {
            if (in.rateeId().equals(userId)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot rate yourself");
            }
            AppUser ratee = teammates.get(in.rateeId());
            if (ratee == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You can only rate members of your group");
            }
            if (!seen.add(in.rateeId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Each teammate can only appear once in one submission");
            }
            if (ratings.existsByMilestone_IdAndRater_IdAndRatee_Id(milestoneId, userId, in.rateeId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "You already rated " + ratee.getFullName() + " for this milestone");
            }
        }

        LocalDateTime now = LocalDateTime.now(clock);
        for (RatingInput in : request.ratings()) {
            ratings.save(new PeerRating(milestone, who.user(), teammates.get(in.rateeId()), in.contribution(),
                    in.reliability(), in.communication(), in.quality(), now));
        }

        Set<String> mine = ratings.findByMilestone_Group_IdAndRater_Id(group.getId(), userId).stream()
                .map(r -> key(r.getMilestone().getId(), r.getRatee().getId()))
                .collect(Collectors.toSet());
        for (RatingInput in : request.ratings()) {
            mine.add(key(milestoneId, in.rateeId()));
        }
        return round(milestone, active, userId, milestoneTasks, mine, today);
    }

    // ---- the supervisor's side ----

    /** Aggregated results for every group the supervisor currently supervises. */
    @Transactional(readOnly = true)
    public List<GroupResult> forSupervisor(Long supervisorId) {
        AppUser user = access.requireUser(supervisorId);
        if (user.getRole() != Role.SUPERVISOR) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only supervisors can see peer results");
        }
        Map<Long, StudentGroup> mine = new LinkedHashMap<>();
        for (Allocation a : allocations.findBySupervisorIdAndStatus(supervisorId, Allocation.Status.ACTIVE)) {
            mine.putIfAbsent(a.getGroup().getId(), a.getGroup());
        }
        List<GroupResult> out = new ArrayList<>();
        for (StudentGroup group : mine.values()) {
            out.add(groupResult(group));
        }
        return out;
    }

    GroupResult groupResult(StudentGroup group) {
        List<GroupMember> active = members.findByGroupIdAndActiveTrue(group.getId());
        int required = PeerEvaluationRules.requiredRaters(active.size());
        List<PeerRating> all = ratings.findByMilestone_Group_Id(group.getId());

        Map<Long, List<PeerRating>> byMilestone = all.stream()
                .collect(Collectors.groupingBy(r -> r.getMilestone().getId()));
        List<MilestoneResult> milestoneResults = new ArrayList<>();
        // what each student received in milestones where the result is already visible
        Map<Long, List<PeerRating>> visibleByStudent = new LinkedHashMap<>();
        for (GroupMember m : active) {
            visibleByStudent.put(m.getMember().getId(), new ArrayList<>());
        }
        for (Milestone ms : milestones.findByGroup_IdOrderBySortOrderAscIdAsc(group.getId())) {
            List<PeerRating> inMilestone = byMilestone.getOrDefault(ms.getId(), List.of());
            if (inMilestone.isEmpty()) {
                continue;
            }
            List<StudentResult> students = new ArrayList<>();
            for (GroupMember m : active) {
                List<PeerRating> received = inMilestone.stream()
                        .filter(r -> r.getRatee().getId().equals(m.getMember().getId()))
                        .toList();
                StudentResult result = PeerEvaluationRules.resultFor(m.getMember(), received, required);
                students.add(result);
                if (!result.hidden()) {
                    visibleByStudent.get(m.getMember().getId()).addAll(received);
                }
            }
            int raterCount = (int) inMilestone.stream().map(r -> r.getRater().getId()).distinct().count();
            milestoneResults.add(new MilestoneResult(ms.getId(), ms.getTitle(), ms.getDueDate(), raterCount,
                    active.size(), students));
        }
        List<StudentResult> overall = new ArrayList<>();
        for (GroupMember m : active) {
            overall.add(PeerEvaluationRules.resultFor(m.getMember(), visibleByStudent.get(m.getMember().getId()),
                    required));
        }
        int flagged = (int) overall.stream().filter(StudentResult::flagged).count();
        return new GroupResult(group.getId(), group.getTrack(), group.getSemester(), active.size(), required,
                flagged, overall, milestoneResults);
    }

    // ---- helpers ----

    private RoundView round(Milestone m, List<GroupMember> active, Long userId, List<MilestoneTask> milestoneTasks,
                            Set<String> mine, LocalDate today) {
        boolean completed = completed(milestoneTasks);
        boolean groupOk = PeerEvaluationRules.groupCanRate(active.size());
        boolean open = groupOk && PeerEvaluationRules.milestoneOpen(completed, m.getDueDate(), today);
        List<TeammateStatus> teammates = new ArrayList<>();
        for (GroupMember gm : active) {
            AppUser u = gm.getMember();
            if (!u.getId().equals(userId)) {
                teammates.add(new TeammateStatus(u.getId(), u.getFullName(), u.getStudentId(),
                        mine.contains(key(m.getId(), u.getId()))));
            }
        }
        boolean someOpen = teammates.stream().anyMatch(t -> !t.rated());
        String note;
        if (!groupOk) {
            note = "Peer ratings need a group of at least two members";
        } else if (!open) {
            note = "Opens when all tasks of this milestone are done or its due date arrives";
        } else if (!someOpen) {
            note = "You have rated all your teammates";
        } else {
            note = null;
        }
        return new RoundView(m.getId(), m.getTitle(), m.getDueDate(), completed, open, open && someOpen, note,
                teammates);
    }

    private boolean isOpen(Milestone m, List<MilestoneTask> milestoneTasks, LocalDate today) {
        return PeerEvaluationRules.milestoneOpen(completed(milestoneTasks), m.getDueDate(), today);
    }

    private static boolean completed(List<MilestoneTask> milestoneTasks) {
        long done = milestoneTasks.stream().filter(MilestoneTask::isDone).count();
        return ProgressCalculator.milestoneCompleted((int) done, milestoneTasks.size());
    }

    private static String key(Long milestoneId, Long rateeId) {
        return milestoneId + ":" + rateeId;
    }
}
