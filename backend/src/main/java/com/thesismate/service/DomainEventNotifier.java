package com.thesismate.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.thesismate.event.MilestoneCompletedEvent;
import com.thesismate.event.TaskAssignedEvent;
import com.thesismate.event.WeeklyReportReminderEvent;
import com.thesismate.event.WeeklyReportReviewedEvent;
import com.thesismate.event.WeeklyReportSubmittedEvent;
import com.thesismate.model.GroupMember;
import com.thesismate.model.NotificationType;
import com.thesismate.repository.GroupMemberRepository;

/**
 * F10: turns the F16 and F17 domain events into notifications, after the publishing transaction has
 * committed. A failure here is logged and never reaches the code that published the event.
 */
@Component
public class DomainEventNotifier {

    private static final Logger log = LoggerFactory.getLogger(DomainEventNotifier.class);

    private final NotificationService notifications;
    private final GroupMemberRepository members;

    public DomainEventNotifier(NotificationService notifications, GroupMemberRepository members) {
        this.notifications = notifications;
        this.members = members;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onMilestoneCompleted(MilestoneCompletedEvent event) {
        safely("milestone", () -> {
            for (GroupMember m : members.findByGroupIdAndActiveTrue(event.groupId())) {
                notifications.create(m.getMember().getId(), NotificationType.MILESTONE, "Milestone completed",
                        "\"" + event.milestoneTitle() + "\" reached 100 percent.", "/milestones");
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onTaskAssigned(TaskAssignedEvent event) {
        safely("task", () -> {
            // Assigning a task to yourself does not need a notification.
            if (event.assigneeId() != null && !event.assigneeId().equals(event.assignedById())) {
                notifications.create(event.assigneeId(), NotificationType.TASK, "Task assigned to you",
                        "\"" + event.taskTitle() + "\" was assigned to you.", "/milestones");
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onWeeklyReportSubmitted(WeeklyReportSubmittedEvent event) {
        safely("weekly report submitted", () -> {
            for (Long supervisorId : event.supervisorIds()) {
                notifications.create(supervisorId, NotificationType.WEEKLY_REPORT, "Weekly report waiting",
                        "A group submitted its report for the week of " + event.weekStart() + ".",
                        "/supervisor/progress");
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onWeeklyReportReminder(WeeklyReportReminderEvent event) {
        safely("weekly report reminder", () -> {
            for (Long memberId : event.memberIds()) {
                notifications.create(memberId, NotificationType.DEADLINE, "Weekly report due",
                        "Your group has not handed in the report for the week of " + event.weekStart()
                                + ". Missing weeks so far: " + event.missingWeeks() + ".",
                        "/weekly-reports");
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onWeeklyReportReviewed(WeeklyReportReviewedEvent event) {
        safely("weekly report reviewed", () -> {
            String outcome = event.outcome().name().toLowerCase().replace('_', ' ');
            String comment = event.comment() == null || event.comment().isBlank() ? "" : " Comment: " + event.comment();
            for (Long memberId : event.memberIds()) {
                notifications.create(memberId, NotificationType.WEEKLY_REPORT, "Weekly report " + outcome,
                        "Your report for the week of " + event.weekStart() + " is " + outcome + "." + comment,
                        "/weekly-reports");
            }
        });
    }

    private void safely(String what, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            log.warn("Could not create {} notifications", what, e);
        }
    }
}