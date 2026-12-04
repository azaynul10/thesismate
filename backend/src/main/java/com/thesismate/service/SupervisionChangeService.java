package com.thesismate.service;

import java.util.EnumSet;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.SupervisionChangeResponse;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionChangeRequest;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.repository.SupervisionChangeRequestRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/**
 * F8: a group asks to replace one of its supervisors. The proposed supervisor agrees first, then the
 * coordinator decides. Approval ends the old allocation and creates the new one in a single transaction;
 * the old allocation is kept as history so F1's slot counts stay correct.
 */
@Service
public class SupervisionChangeService {

    private static final EnumSet<SupervisionChangeRequest.Status> OPEN = EnumSet.of(
            SupervisionChangeRequest.Status.PENDING_SUPERVISOR,
            SupervisionChangeRequest.Status.PENDING_COORDINATOR);

    private final AppUserRepository users;
    private final StudentGroupRepository groups;
    private final GroupMemberRepository members;
    private final SupervisionChangeRequestRepository changes;
    private final AllocationRepository allocations;
    private final SupervisorCapacityLookup lookup;
    private final EntityManager entityManager;

    public SupervisionChangeService(AppUserRepository users,
                                    StudentGroupRepository groups,
                                    GroupMemberRepository members,
                                    SupervisionChangeRequestRepository changes,
                                    AllocationRepository allocations,
                                    SupervisorCapacityLookup lookup,
                                    EntityManager entityManager) {
        this.users = users;
        this.groups = groups;
        this.members = members;
        this.changes = changes;
        this.allocations = allocations;
        this.lookup = lookup;
        this.entityManager = entityManager;
    }

    @Transactional
    public SupervisionChangeResponse create(Long userId, Long groupId, Long allocationId,
                                            Long newSupervisorId, String reason) {
        // Lock the group so two clicks at once cannot create two open changes.
        StudentGroup group = groups.findByIdForUpdate(groupId)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Group not found"));
        if (group.getStatus() != StudentGroup.Status.ACTIVE) {
            throw error(HttpStatus.CONFLICT, "This group is no longer active");
        }
        if (!group.getLeader().getId().equals(userId)) {
            throw error(HttpStatus.FORBIDDEN, "Only the group leader can request a supervisor change");
        }
        if (allocationId == null || newSupervisorId == null || reason == null || reason.isBlank()) {
            throw error(HttpStatus.BAD_REQUEST, "The current supervisor, the new supervisor and a reason are required");
        }
        Allocation allocation = allocations.findById(allocationId)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Supervisor assignment not found"));
        if (!allocation.getGroup().getId().equals(groupId)) {
            throw error(HttpStatus.BAD_REQUEST, "That supervisor does not belong to your group");
        }
        if (allocation.getStatus() != Allocation.Status.ACTIVE) {
            throw error(HttpStatus.CONFLICT, "That supervisor is no longer assigned to your group");
        }
        AppUser newSupervisor = users.findById(newSupervisorId)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Supervisor not found"));
        if (newSupervisor.getRole() != Role.SUPERVISOR) {
            throw error(HttpStatus.BAD_REQUEST, "That user is not a supervisor");
        }
        if (newSupervisor.getId().equals(allocation.getSupervisor().getId())) {
            throw error(HttpStatus.BAD_REQUEST, "Choose a different supervisor than the current one");
        }
        checkNewSupervisor(newSupervisor.getId(), group);
        if (changes.existsByAllocationIdAndStatusIn(allocationId, OPEN)) {
            throw error(HttpStatus.CONFLICT, "There is already an open change request for this supervisor");
        }

        SupervisionChangeRequest change = new SupervisionChangeRequest(
                group, allocation, newSupervisor, reason.trim(), group.getLeader());
        return toResponse(changes.save(change));
    }

    @Transactional
    public SupervisionChangeResponse withdraw(Long userId, Long changeId) {
        SupervisionChangeRequest change = lockedChange(changeId);
        if (!change.getGroup().getLeader().getId().equals(userId)) {
            throw error(HttpStatus.FORBIDDEN, "Only the group leader can withdraw a change request");
        }
        if (!change.getStatus().isOpen()) {
            throw error(HttpStatus.CONFLICT, statusMessage(change));
        }
        change.withdraw();
        return toResponse(change);
    }

    /** The proposed supervisor agrees. Nothing is reserved yet, capacity is checked again at approval. */
    @Transactional
    public SupervisionChangeResponse supervisorAccept(Long userId, Long changeId) {
        SupervisionChangeRequest change = lockedChange(changeId);
        requireAddressedTo(change, userId);
        requireStatus(change, SupervisionChangeRequest.Status.PENDING_SUPERVISOR);
        requireAllocationActive(change);
        checkNewSupervisor(userId, change.getGroup());
        change.supervisorAccept();
        return toResponse(change);
    }

    @Transactional
    public SupervisionChangeResponse supervisorReject(Long userId, Long changeId, String reason) {
        SupervisionChangeRequest change = lockedChange(changeId);
        requireAddressedTo(change, userId);
        requireReason(reason);
        requireStatus(change, SupervisionChangeRequest.Status.PENDING_SUPERVISOR);
        change.supervisorReject(reason);
        return toResponse(change);
    }

    /**
     * Approval runs in one transaction: lock the new supervisor and the group (same order as F7 accept),
     * re-check every rule, end the old allocation and create the new one. If anything fails, nothing
     * changes and the current supervisor is kept.
     */
    @Transactional
    public SupervisionChangeResponse approve(Long coordinatorId, Long changeId) {
        AppUser coordinator = requireCoordinator(coordinatorId);
        SupervisionChangeRequest probe = changes.findById(changeId)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Change request not found"));
        Long newSupervisorId = probe.getNewSupervisor().getId();

        entityManager.find(AppUser.class, newSupervisorId, LockModeType.PESSIMISTIC_WRITE);
        StudentGroup group = groups.findByIdForUpdate(probe.getGroup().getId())
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Group not found"));
        SupervisionChangeRequest change = lockedChange(changeId);
        // The request may have been withdrawn while we waited for the locks.
        entityManager.refresh(change);

        requireStatus(change, SupervisionChangeRequest.Status.PENDING_COORDINATOR);
        if (group.getStatus() != StudentGroup.Status.ACTIVE) {
            throw error(HttpStatus.CONFLICT, "This group is no longer active");
        }
        requireAllocationActive(change);
        checkNewSupervisor(newSupervisorId, group);

        change.getAllocation().end();
        change.approve(coordinator);
        allocations.save(Allocation.fromChange(group, change.getNewSupervisor(),
                change.getSupervisorRole(), group.getSemester(), change));
        return toResponse(change);
    }

    @Transactional
    public SupervisionChangeResponse coordinatorReject(Long coordinatorId, Long changeId, String reason) {
        AppUser coordinator = requireCoordinator(coordinatorId);
        requireReason(reason);
        SupervisionChangeRequest change = lockedChange(changeId);
        requireStatus(change, SupervisionChangeRequest.Status.PENDING_COORDINATOR);
        change.coordinatorReject(coordinator, reason);
        return toResponse(change);
    }

    @Transactional(readOnly = true)
    public List<SupervisionChangeResponse> getGroupChanges(Long userId, Long groupId) {
        boolean isMember = members.findByGroupIdAndActiveTrue(groupId).stream()
                .anyMatch(m -> m.getMember().getId().equals(userId));
        if (!isMember) {
            throw error(HttpStatus.FORBIDDEN, "You are not a member of this group");
        }
        return changes.findByGroupIdOrderByCreatedAtDesc(groupId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<SupervisionChangeResponse> getPendingForSupervisor(Long supervisorId) {
        return changes.findByNewSupervisorIdAndStatusOrderByCreatedAtAsc(
                        supervisorId, SupervisionChangeRequest.Status.PENDING_SUPERVISOR).stream()
                .map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<SupervisionChangeResponse> getPendingForCoordinator() {
        return changes.findByStatusOrderByCreatedAtAsc(SupervisionChangeRequest.Status.PENDING_COORDINATOR)
                .stream().map(this::toResponse).toList();
    }

    // ---- helpers ----

    /** The rules the new supervisor must satisfy, checked when asking, when agreeing and again at approval. */
    private void checkNewSupervisor(Long supervisorId, StudentGroup group) {
        if (!lookup.tracksFor(supervisorId).contains(group.getTrack())) {
            throw error(HttpStatus.BAD_REQUEST, "This supervisor does not supervise the "
                    + group.getTrack() + " track");
        }
        if (allocations.existsByGroupIdAndSupervisorIdAndStatus(group.getId(), supervisorId,
                Allocation.Status.ACTIVE)) {
            throw error(HttpStatus.CONFLICT, "This supervisor is already assigned to the group");
        }
        long used = allocations.countBySupervisorIdAndSemesterAndStatus(
                supervisorId, group.getSemester(), Allocation.Status.ACTIVE);
        if (used >= lookup.capacityFor(supervisorId, group.getSemester())) {
            throw error(HttpStatus.CONFLICT, "This supervisor has no free slots this semester");
        }
    }

    private SupervisionChangeRequest lockedChange(Long changeId) {
        return changes.findByIdForUpdate(changeId)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Change request not found"));
    }

    private AppUser requireCoordinator(Long userId) {
        AppUser user = users.findById(userId)
                .orElseThrow(() -> error(HttpStatus.FORBIDDEN, "Only a coordinator can decide a supervisor change"));
        if (user.getRole() != Role.COORDINATOR) {
            throw error(HttpStatus.FORBIDDEN, "Only a coordinator can decide a supervisor change");
        }
        return user;
    }

    private void requireAddressedTo(SupervisionChangeRequest change, Long supervisorId) {
        if (!change.getNewSupervisor().getId().equals(supervisorId)) {
            throw error(HttpStatus.FORBIDDEN, "This request is not addressed to you");
        }
    }

    private void requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw error(HttpStatus.BAD_REQUEST, "A reason is required to reject a request");
        }
    }

    private void requireStatus(SupervisionChangeRequest change, SupervisionChangeRequest.Status expected) {
        if (change.getStatus() != expected) {
            throw error(HttpStatus.CONFLICT, statusMessage(change));
        }
    }

    private void requireAllocationActive(SupervisionChangeRequest change) {
        if (change.getAllocation().getStatus() != Allocation.Status.ACTIVE) {
            throw error(HttpStatus.CONFLICT, "The current supervisor assignment has already ended");
        }
    }

    private String statusMessage(SupervisionChangeRequest change) {
        return "This change request is " + change.getStatus().name().toLowerCase().replace('_', ' ');
    }

    private SupervisionChangeResponse toResponse(SupervisionChangeRequest c) {
        List<String> memberNames = members.findByGroupIdAndActiveTrue(c.getGroup().getId()).stream()
                .map(m -> m.getMember().getFullName() + " (" + m.getMember().getStudentId() + ")")
                .toList();
        AppUser current = c.getAllocation().getSupervisor();
        return new SupervisionChangeResponse(
                c.getId(), c.getGroup().getId(), c.getGroup().getTrack(), c.getGroup().getSemester(),
                c.getAllocation().getId(), current.getId(), current.getFullName(),
                c.getNewSupervisor().getId(), c.getNewSupervisor().getFullName(), c.getSupervisorRole(),
                c.getReason(), c.getStatus().name(), c.getSupervisorResponseReason(),
                c.getCoordinatorDecisionReason(), memberNames, c.getCreatedAt(),
                c.getSupervisorRespondedAt(), c.getClosedAt());
    }

    private ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}