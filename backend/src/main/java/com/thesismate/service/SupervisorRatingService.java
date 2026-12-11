package com.thesismate.service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.RatingDtos.ModerationView;
import com.thesismate.dto.RatingDtos.PublicComment;
import com.thesismate.dto.RatingDtos.RateableView;
import com.thesismate.dto.RatingDtos.SummaryView;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.Role;
import com.thesismate.model.SupervisorRating;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.SupervisorRatingRepository;

/**
 * F4: verified supervisor feedback. Only students of a group whose supervision is formally completed
 * may rate that supervisor, once per supervision. Averages are shown only after MIN_RATINGS visible
 * ratings, so one rating cannot define a supervisor. The coordinator can hide inappropriate feedback.
 */
@Service
public class SupervisorRatingService {

    public static final int MIN_RATINGS = 3;

    private final SupervisorRatingRepository ratings;
    private final AllocationRepository allocations;
    private final GroupMemberRepository members;
    private final AppUserRepository users;
    private final SupervisionCompletionPolicy completion;

    public SupervisorRatingService(SupervisorRatingRepository ratings, AllocationRepository allocations,
                                   GroupMemberRepository members, AppUserRepository users,
                                   SupervisionCompletionPolicy completion) {
        this.ratings = ratings;
        this.allocations = allocations;
        this.members = members;
        this.users = users;
        this.completion = completion;
    }

    // ---- student ----

    @Transactional(readOnly = true)
    public List<RateableView> rateable(Long studentId) {
        Set<Long> groupIds = members.findByMemberId(studentId).stream()
                .map(m -> m.getGroup().getId())
                .collect(Collectors.toSet());
        if (groupIds.isEmpty()) {
            return List.of();
        }
        List<Allocation> found = allocations.findByGroupIdInOrderByCreatedAtDesc(groupIds);
        Set<Long> rated = ratings.findByStudentIdAndAllocationIdIn(studentId,
                        found.stream().map(Allocation::getId).toList()).stream()
                .map(r -> r.getAllocation().getId())
                .collect(Collectors.toSet());
        return found.stream().map(a -> {
            boolean done = completion.isCompleted(a);
            boolean already = rated.contains(a.getId());
            String note = already ? "You already rated this supervision"
                    : done ? "You can rate this supervision"
                    : "You can rate after the supervision is formally completed";
            return new RateableView(a.getId(), a.getSupervisor().getId(), a.getSupervisor().getFullName(),
                    a.getSupervisorRole(), a.getSemester(), done, already, done && !already, note);
        }).toList();
    }

    @Transactional
    public RateableView rate(Long studentId, Long allocationId, int score, String comment) {
        AppUser student = requireUser(studentId);
        if (student.getRole() != Role.STUDENT) {
            throw error(HttpStatus.FORBIDDEN, "Only students can rate supervisors");
        }
        Allocation allocation = allocations.findById(allocationId)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Supervision not found"));
        // verified: shudhu oi group er student rate korte parbe
        if (!members.existsByGroupIdAndMemberId(allocation.getGroup().getId(), studentId)) {
            throw error(HttpStatus.FORBIDDEN, "You were not in the group this supervisor supervised");
        }
        if (!completion.isCompleted(allocation)) {
            throw error(HttpStatus.CONFLICT, "You can rate only after the supervision is formally completed");
        }
        if (ratings.existsByAllocationIdAndStudentId(allocationId, studentId)) {
            throw error(HttpStatus.CONFLICT, "You already rated this supervision");
        }
        if (score < 1 || score > 5) {
            throw error(HttpStatus.BAD_REQUEST, "Score is 1 to 5");
        }
        ratings.save(new SupervisorRating(allocation, student, score, comment));
        return new RateableView(allocation.getId(), allocation.getSupervisor().getId(),
                allocation.getSupervisor().getFullName(), allocation.getSupervisorRole(), allocation.getSemester(),
                true, true, false, "Thank you, your rating was saved");
    }

    // ---- everyone ----

    @Transactional(readOnly = true)
    public SummaryView summary(Long supervisorId) {
        AppUser supervisor = requireUser(supervisorId);
        if (supervisor.getRole() != Role.SUPERVISOR) {
            throw error(HttpStatus.NOT_FOUND, "Supervisor not found");
        }
        List<SupervisorRating> visible = ratings.findBySupervisorIdAndHiddenFalseOrderByCreatedAtDesc(supervisorId);
        long count = visible.size();
        Double average = null;
        String note;
        if (count >= MIN_RATINGS) {
            double avg = visible.stream().mapToInt(SupervisorRating::getScore).average().orElse(0);
            average = Math.round(avg * 10) / 10.0;
            note = "Average of " + count + " verified ratings";
        } else {
            note = "Average is shown after " + MIN_RATINGS + " verified ratings (" + count + " so far)";
        }
        List<PublicComment> comments = visible.stream()
                .filter(r -> r.getComment() != null)
                .map(r -> new PublicComment(r.getScore(), r.getComment(), r.getCreatedAt()))
                .toList();
        return new SummaryView(supervisorId, supervisor.getFullName(), count, average, MIN_RATINGS, note,
                count >= MIN_RATINGS ? comments : List.of());
    }

    // ---- coordinator ----

    @Transactional(readOnly = true)
    public List<ModerationView> allForCoordinator() {
        return ratings.findAllByOrderByCreatedAtDesc().stream().map(this::toModeration).toList();
    }

    @Transactional
    public ModerationView hide(Long coordinatorId, Long ratingId, String reason) {
        AppUser coordinator = requireUser(coordinatorId);
        if (reason == null || reason.isBlank()) {
            throw error(HttpStatus.BAD_REQUEST, "A reason is required");
        }
        SupervisorRating rating = ratings.findById(ratingId)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Rating not found"));
        if (rating.isHidden()) {
            throw error(HttpStatus.CONFLICT, "This rating is already hidden");
        }
        rating.hide(coordinator, reason);
        return toModeration(rating);
    }

    private ModerationView toModeration(SupervisorRating r) {
        return new ModerationView(r.getId(), r.getSupervisor().getId(), r.getSupervisor().getFullName(),
                r.getStudent().getId(), r.getStudent().getFullName(), r.getScore(), r.getComment(), r.isHidden(),
                r.getHiddenReason(), r.getHiddenBy() == null ? null : r.getHiddenBy().getFullName(), r.getCreatedAt());
    }

    private AppUser requireUser(Long id) {
        return users.findById(id).orElseThrow(() -> error(HttpStatus.NOT_FOUND, "User not found"));
    }

    private ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
