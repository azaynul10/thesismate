package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.thesismate.event.MilestoneCompletedEvent;
import com.thesismate.event.TaskAssignedEvent;
import com.thesismate.event.WeeklyReportReminderEvent;
import com.thesismate.event.WeeklyReportReviewedEvent;
import com.thesismate.event.WeeklyReportSubmittedEvent;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.NotificationType;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.Track;
import com.thesismate.model.WeeklyReportStatus;
import com.thesismate.repository.GroupMemberRepository;

class DomainEventNotifierTest {

    private final NotificationService notifications = mock(NotificationService.class);
    private final GroupMemberRepository members = mock(GroupMemberRepository.class);
    private final DomainEventNotifier notifier = new DomainEventNotifier(notifications, members);
    private final LocalDate week = LocalDate.of(2026, 11, 30);

    private AppUser person(long id) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, Role.STUDENT, "pw", "2000000" + id);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    @Test
    void aCompletedMilestoneNotifiesEveryMember() {
        AppUser one = person(1L);
        AppUser two = person(2L);
        StudentGroup group = new StudentGroup(Track.THESIS, "Spring 2027", one);
        when(members.findByGroupIdAndActiveTrue(10L))
                .thenReturn(List.of(new GroupMember(group, one), new GroupMember(group, two)));

        notifier.onMilestoneCompleted(new MilestoneCompletedEvent(3L, 10L, "Literature review"));

        verify(notifications).create(eq(1L), eq(NotificationType.MILESTONE), anyString(), anyString(), anyString());
        verify(notifications).create(eq(2L), eq(NotificationType.MILESTONE), anyString(), anyString(), anyString());
    }

    @Test
    void anAssignedTaskNotifiesTheAssignee() {
        notifier.onTaskAssigned(new TaskAssignedEvent(4L, 10L, "Write intro", 5L, 6L));
        verify(notifications).create(eq(5L), eq(NotificationType.TASK), anyString(), anyString(), anyString());
    }

    @Test
    void aTaskYouAssignToYourselfIsNotNotified() {
        notifier.onTaskAssigned(new TaskAssignedEvent(4L, 10L, "Write intro", 5L, 5L));
        verify(notifications, never()).create(any(), any(), anyString(), anyString(), any());
    }

    @Test
    void aSubmittedReportNotifiesTheSupervisors() {
        notifier.onWeeklyReportSubmitted(new WeeklyReportSubmittedEvent(7L, 10L, week, List.of(20L, 21L)));
        verify(notifications).create(eq(20L), eq(NotificationType.WEEKLY_REPORT), anyString(), anyString(), anyString());
        verify(notifications).create(eq(21L), eq(NotificationType.WEEKLY_REPORT), anyString(), anyString(), anyString());
    }

    @Test
    void aReminderNotifiesTheMembersAsADeadline() {
        notifier.onWeeklyReportReminder(new WeeklyReportReminderEvent(10L, week, 2, List.of(1L, 2L)));
        verify(notifications).create(eq(1L), eq(NotificationType.DEADLINE), anyString(), anyString(), anyString());
        verify(notifications).create(eq(2L), eq(NotificationType.DEADLINE), anyString(), anyString(), anyString());
    }

    @Test
    void aReviewedReportNotifiesTheMembers() {
        WeeklyReportStatus outcome = WeeklyReportStatus.values()[0];
        notifier.onWeeklyReportReviewed(new WeeklyReportReviewedEvent(7L, 10L, week, outcome, "Good", List.of(1L)));
        verify(notifications).create(eq(1L), eq(NotificationType.WEEKLY_REPORT), anyString(), anyString(), anyString());
    }

    @Test
    void aFailureNeverReachesThePublisher() {
        doThrow(new RuntimeException("db down")).when(notifications)
                .create(any(), any(), anyString(), anyString(), any());
        assertDoesNotThrow(() -> notifier.onTaskAssigned(new TaskAssignedEvent(4L, 10L, "Write intro", 5L, 6L)));
    }
}