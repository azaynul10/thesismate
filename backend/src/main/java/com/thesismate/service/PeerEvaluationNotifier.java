package com.thesismate.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

import com.thesismate.event.MilestoneCompletedEvent;
import com.thesismate.model.GroupMember;
import com.thesismate.model.NotificationType;
import com.thesismate.repository.GroupMemberRepository;

/**
 * F9: when a milestone reaches 100 percent (F16), the members of a group of two or more are asked to rate
 * their teammates. Runs after the task update has committed and never breaks it.
 */
@Component
public class PeerEvaluationNotifier {

    private static final Logger log = LoggerFactory.getLogger(PeerEvaluationNotifier.class);

    private final NotificationService notifications;
    private final GroupMemberRepository members;

    public PeerEvaluationNotifier(NotificationService notifications, GroupMemberRepository members) {
        this.notifications = notifications;
        this.members = members;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onMilestoneCompleted(MilestoneCompletedEvent event) {
        try {
            List<GroupMember> active = members.findByGroupIdAndActiveTrue(event.groupId());
            if (!PeerEvaluationRules.groupCanRate(active.size())) {
                return;
            }
            for (GroupMember m : active) {
                notifications.create(m.getMember().getId(), NotificationType.EVALUATION,
                        "Rate your teammates",
                        "\"" + event.milestoneTitle() + "\" is complete. Rate your teammates' contribution, privately.",
                        "/peer-evaluation");
            }
        } catch (RuntimeException e) {
            log.warn("Could not create peer evaluation notifications", e);
        }
    }
}
