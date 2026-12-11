package com.thesismate.service;

import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.Allocation;
import com.thesismate.model.NotificationType;
import com.thesismate.model.StudentGroup;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.StudentGroupRepository;

/**
 * F7: formally completes a group's supervision. F19 calls completeSupervision(groupId) when the final
 * result is released; the coordinator can also do it directly. All ACTIVE allocations of the group
 * become COMPLETED in one transaction, which frees the supervisors' slots (F1 counts ACTIVE only)
 * and lets the students rate their supervisors (F4). F10: students and supervisors are told.
 */
@Service
public class SupervisionCompletionService {

    private final StudentGroupRepository groups;
    private final AllocationRepository allocations;
    private final GroupMemberRepository members;
    private final ApplicationEventPublisher events;

    public SupervisionCompletionService(StudentGroupRepository groups, AllocationRepository allocations,
                                        GroupMemberRepository members, ApplicationEventPublisher events) {
        this.groups = groups;
        this.allocations = allocations;
        this.members = members;
        this.events = events;
    }

    /**
     * For other features such as F19. Safe to call twice: when nothing is active it does nothing
     * and returns 0, otherwise it returns how many allocations were completed.
     */
    @Transactional
    public int completeSupervision(Long groupId) {
        // Lock the group so two callers cannot complete the same supervision at once.
        StudentGroup group = groups.findByIdForUpdate(groupId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found"));
        List<Allocation> active = allocations.findByGroupIdAndStatus(groupId, Allocation.Status.ACTIVE);
        if (active.isEmpty()) {
            return 0;
        }
        for (Allocation allocation : active) {
            allocation.complete();
        }
        allocations.saveAll(active);
        notifyEveryone(group, active);
        return active.size();
    }

    /** The coordinator's direct action: a group with nothing to complete is reported, not ignored. */
    @Transactional
    public int completeForCoordinator(Long groupId) {
        int completed = completeSupervision(groupId);
        if (completed == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This group has no active supervision to complete");
        }
        return completed;
    }

    private void notifyEveryone(StudentGroup group, List<Allocation> completed) {
        String semester = group.getSemester();
        for (var member : members.findByGroupIdAndActiveTrue(group.getId())) {
            tell(member.getMember().getId(), "Supervision completed",
                    "Your supervision for " + semester + " is complete. You can now rate your supervisor.",
                    "/feedback");
        }
        for (Allocation allocation : completed) {
            Long supervisorId = allocation.getSupervisor().getId();
            tell(supervisorId, "Supervision completed",
                    "Your supervision of a " + semester + " group is complete. Students can now rate it.",
                    "/ratings/" + supervisorId);
        }
    }

    private void tell(Long recipientId, String title, String message, String link) {
        events.publishEvent(new NotificationRequestedEvent(
                recipientId, NotificationType.SUPERVISION_DECISION, title, message, link));
    }
}