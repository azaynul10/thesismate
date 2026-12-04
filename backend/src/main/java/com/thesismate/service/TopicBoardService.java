package com.thesismate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.SupervisionRequestResponse;
import com.thesismate.dto.TopicPostRequest;
import com.thesismate.dto.TopicPostView;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.TopicPost;
import com.thesismate.model.Track;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.StudentRecordRepository;
import com.thesismate.repository.SupervisionRequestRepository;
import com.thesismate.repository.TopicPostRepository;

/**
 * F5: supervisors publish thesis topics / project ideas, students browse them and the group leader applies.
 * An application is a normal F7 supervision request linked to the post, so the F7 limits (3 pending,
 * capacity, expiry) still apply. A post closes when its positions are taken or its deadline passes.
 */
@Service
public class TopicBoardService {

    private final TopicPostRepository posts;
    private final SupervisionRequestRepository requests;
    private final AppUserRepository users;
    private final GroupMemberRepository members;
    private final StudentRecordRepository records;
    private final EligibilityService eligibility;
    private final SupervisorCapacityLookup lookup;
    private final SupervisionRequestService supervision;
    private final Clock clock;

    public TopicBoardService(TopicPostRepository posts, SupervisionRequestRepository requests,
                             AppUserRepository users, GroupMemberRepository members,
                             StudentRecordRepository records, EligibilityService eligibility,
                             SupervisorCapacityLookup lookup, SupervisionRequestService supervision,
                             Clock clock) {
        this.posts = posts;
        this.requests = requests;
        this.users = users;
        this.members = members;
        this.records = records;
        this.eligibility = eligibility;
        this.lookup = lookup;
        this.supervision = supervision;
        this.clock = clock;
    }

    // ---- supervisor side ----

    @Transactional
    public TopicPostView create(Long supervisorId, TopicPostRequest req) {
        AppUser supervisor = requireUser(supervisorId);
        if (req.track() == Track.INTERNSHIP) {
            throw error(HttpStatus.BAD_REQUEST, "Internships use the placement workflow, not the topic board");
        }
        if (!lookup.tracksFor(supervisorId).contains(req.track())) {
            throw error(HttpStatus.BAD_REQUEST, "Add the " + req.track()
                    + " track to your supervision profile before posting for it");
        }
        requireDeadlineNotPast(req.deadline());
        TopicPost post = posts.save(new TopicPost(supervisor, req.track(), req.semester().trim(), req.title(),
                req.problemStatement(), req.prerequisites(), req.positions(), req.deadline()));
        return toView(post, 0, 0, null);
    }

    @Transactional
    public TopicPostView update(Long supervisorId, Long postId, TopicPostRequest req) {
        TopicPost post = requireOwnPost(supervisorId, postId);
        if (post.getStatus() == TopicPost.Status.CLOSED) {
            throw error(HttpStatus.CONFLICT, "A closed post cannot be edited");
        }
        if (req.track() != post.getTrack() || !req.semester().trim().equals(post.getSemester())) {
            throw error(HttpStatus.BAD_REQUEST, "Track and semester cannot change. Close this post and create a new one");
        }
        long accepted = requests.countByTopicPostIdAndStatus(postId, SupervisionRequest.Status.ACCEPTED);
        if (req.positions() < accepted) {
            throw error(HttpStatus.CONFLICT, accepted + " groups are already accepted, so positions cannot be lower");
        }
        if (!req.deadline().equals(post.getDeadline())) {
            requireDeadlineNotPast(req.deadline());
        }
        post.edit(req.title(), req.problemStatement(), req.prerequisites(), req.positions(), req.deadline());
        post.syncFilled(accepted);
        if (post.getStatus() == TopicPost.Status.FILLED) {
            withdrawPending(postId);
        }
        long pending = requests.countByTopicPostIdAndStatus(postId, SupervisionRequest.Status.PENDING);
        return toView(post, accepted, pending, null);
    }

    /** Closing stops new applications and withdraws the pending ones; accepted groups keep their supervisor. */
    @Transactional
    public TopicPostView close(Long supervisorId, Long postId) {
        TopicPost post = requireOwnPost(supervisorId, postId);
        if (post.getStatus() != TopicPost.Status.CLOSED) {
            post.close();
            withdrawPending(postId);
        }
        long accepted = requests.countByTopicPostIdAndStatus(postId, SupervisionRequest.Status.ACCEPTED);
        return toView(post, accepted, 0, null);
    }

    @Transactional(readOnly = true)
    public List<TopicPostView> mine(Long supervisorId) {
        return toViews(posts.findBySupervisorIdOrderByCreatedAtDesc(supervisorId), null);
    }

    // ---- student side ----

    @Transactional(readOnly = true)
    public List<TopicPostView> board(Long userId, String semester, Track track, boolean openOnly) {
        if (semester == null || semester.isBlank()) {
            throw error(HttpStatus.BAD_REQUEST, "Semester is required");
        }
        AppUser user = requireUser(userId);
        List<TopicPost> found = track == null
                ? posts.findBySemesterOrderByDeadlineAscIdAsc(semester.trim())
                : posts.findBySemesterAndTrackOrderByDeadlineAscIdAsc(semester.trim(), track);
        List<TopicPostView> views = toViews(found, user);
        return openOnly ? views.stream().filter(v -> "OPEN".equals(v.status())).toList() : views;
    }

    @Transactional
    public SupervisionRequestResponse apply(Long userId, Long postId, String pitch) {
        AppUser user = requireUser(userId);
        TopicPost post = posts.findById(postId)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Topic post not found"));
        long accepted = requests.countByTopicPostIdAndStatus(postId, SupervisionRequest.Status.ACCEPTED);
        List<String> blockers = applyBlockers(user, post, accepted, new HashMap<>());
        if (!blockers.isEmpty()) {
            throw error(HttpStatus.CONFLICT, blockers.get(0));
        }
        StudentGroup group = activeGroupOf(userId).orElseThrow();
        // baki sob rule (3 pending, capacity, lock) F7 er sendRequest e check hoy
        return supervision.sendRequest(userId, group.getId(), post.getSupervisor().getId(),
                SupervisorRole.SUPERVISOR, pitch, postId);
    }

    // ---- rules ----

    /** Why this student's group cannot apply to the post. Empty list = it can. */
    List<String> applyBlockers(AppUser user, TopicPost post, long accepted, Map<Long, List<String>> memberCache) {
        List<String> blockers = new ArrayList<>();
        String state = effectiveStatus(post, accepted);
        if (!"OPEN".equals(state)) {
            blockers.add(switch (state) {
                case "FILLED" -> "All positions on this topic are already taken";
                case "EXPIRED" -> "The application deadline for this topic has passed";
                default -> "This topic post is closed";
            });
        }
        Optional<StudentGroup> maybeGroup = activeGroupOf(user.getId());
        if (maybeGroup.isEmpty()) {
            blockers.add("Create or join a group first");
            return blockers;
        }
        StudentGroup group = maybeGroup.get();
        if (group.getStatus() != StudentGroup.Status.ACTIVE) {
            blockers.add("Your group is no longer active");
        }
        if (!group.getLeader().getId().equals(user.getId())) {
            blockers.add("Only your group leader can apply");
        }
        if (group.getTrack() != post.getTrack()) {
            blockers.add("This post is for the " + post.getTrack() + " track, your group is " + group.getTrack());
        }
        if (!group.getSemester().equals(post.getSemester())) {
            blockers.add("This post is for " + post.getSemester() + ", your group is in " + group.getSemester());
        }
        blockers.addAll(memberCache.computeIfAbsent(group.getId(), id -> memberProblems(id, post.getTrack())));
        return blockers;
    }

    // F6 er eligibility rule abar check kori, karon coordinator record update korte pare
    private List<String> memberProblems(Long groupId, Track track) {
        List<String> problems = new ArrayList<>();
        for (GroupMember m : members.findByGroupIdAndActiveTrue(groupId)) {
            AppUser member = m.getMember();
            for (String p : eligibility.checkStudent(
                    records.findByStudentId(member.getStudentId()).orElse(null), track)) {
                problems.add(member.getFullName() + ": " + p);
            }
        }
        return problems;
    }

    String effectiveStatus(TopicPost post, long accepted) {
        if (post.getStatus() == TopicPost.Status.CLOSED) {
            return "CLOSED";
        }
        if (post.getStatus() == TopicPost.Status.FILLED || accepted >= post.getPositions()) {
            return "FILLED";
        }
        return post.isPastDeadline(LocalDate.now(clock)) ? "EXPIRED" : "OPEN";
    }

    // ---- helpers ----

    private List<TopicPostView> toViews(List<TopicPost> found, AppUser viewer) {
        List<Long> ids = found.stream().map(TopicPost::getId).toList();
        Map<Long, Long> accepted = countPerPost(ids, SupervisionRequest.Status.ACCEPTED);
        Map<Long, Long> pending = countPerPost(ids, SupervisionRequest.Status.PENDING);
        AppUser student = viewer != null && viewer.getRole() == Role.STUDENT ? viewer : null;
        Map<Long, List<String>> memberCache = new HashMap<>();
        return found.stream()
                .map(p -> {
                    long acc = accepted.getOrDefault(p.getId(), 0L);
                    List<String> blockers = student == null ? null : applyBlockers(student, p, acc, memberCache);
                    return toView(p, acc, pending.getOrDefault(p.getId(), 0L), blockers);
                })
                .toList();
    }

    private Map<Long, Long> countPerPost(Collection<Long> ids, SupervisionRequest.Status status) {
        Map<Long, Long> counts = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Object[] row : requests.countPerTopicPost(ids, status)) {
                counts.put((Long) row[0], (Long) row[1]);
            }
        }
        return counts;
    }

    private TopicPostView toView(TopicPost p, long accepted, long pending, List<String> blockers) {
        return new TopicPostView(
                p.getId(), p.getSupervisor().getId(), p.getSupervisor().getFullName(), p.getTrack(),
                p.getSemester(), p.getTitle(), p.getProblemStatement(), p.getPrerequisites(),
                p.getPositions(), accepted, Math.max(0, p.getPositions() - accepted), pending,
                p.getDeadline(), effectiveStatus(p, accepted), blockers);
    }

    private void withdrawPending(Long postId) {
        requests.findByTopicPostIdAndStatus(postId, SupervisionRequest.Status.PENDING)
                .forEach(SupervisionRequest::withdraw);
    }

    private Optional<StudentGroup> activeGroupOf(Long userId) {
        return members.findByMemberIdAndActiveTrue(userId).map(GroupMember::getGroup);
    }

    private TopicPost requireOwnPost(Long supervisorId, Long postId) {
        TopicPost post = posts.findById(postId)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Topic post not found"));
        if (!post.getSupervisor().getId().equals(supervisorId)) {
            throw error(HttpStatus.FORBIDDEN, "You can only change your own posts");
        }
        return post;
    }

    private void requireDeadlineNotPast(LocalDate deadline) {
        if (deadline.isBefore(LocalDate.now(clock))) {
            throw error(HttpStatus.BAD_REQUEST, "The deadline cannot be in the past");
        }
    }

    private AppUser requireUser(Long userId) {
        return users.findById(userId)
                .orElseThrow(() -> error(HttpStatus.UNAUTHORIZED, "Not logged in"));
    }

    private ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
