package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.MeetingDtos.ActionInput;
import com.thesismate.dto.MeetingDtos.BookRequest;
import com.thesismate.dto.MeetingDtos.GroupMeetingsView;
import com.thesismate.dto.MeetingDtos.MeetingView;
import com.thesismate.dto.MeetingDtos.MinutesRequest;
import com.thesismate.dto.MeetingDtos.SlotRequest;
import com.thesismate.dto.MeetingDtos.SlotView;
import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Meeting;
import com.thesismate.model.MeetingSlot;
import com.thesismate.model.MeetingSlotStatus;
import com.thesismate.model.MeetingStatus;
import com.thesismate.model.NotificationType;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.TaskSource;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.MeetingRepository;
import com.thesismate.repository.MeetingSlotRepository;
import com.thesismate.repository.StudentGroupRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MeetingServiceTest {

    /** Thursday 19 November 2026, 10:00. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-19T10:00:00Z"), ZoneId.of("UTC"));
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 19, 10, 0);

    @Mock AppUserRepository users;
    @Mock StudentGroupRepository groups;
    @Mock GroupMemberRepository members;
    @Mock AllocationRepository allocations;
    @Mock MeetingSlotRepository slots;
    @Mock MeetingRepository meetings;
    @Mock MilestoneService milestones;
    @Mock EntityManager entityManager;
    @Mock ApplicationEventPublisher events;
    @Mock Allocation allocation;

    private MeetingService service;
    private AppUser alice;
    private AppUser bob;
    private AppUser outsider;
    private AppUser supervisor;
    private AppUser otherSupervisor;
    private StudentGroup group;

    @BeforeEach
    void setUp() {
        GroupAccessService access = new GroupAccessService(users, groups, members, allocations);
        service = new MeetingService(slots, meetings, allocations, members, groups, access, milestones,
                entityManager, events, CLOCK);
        alice = person(1L, Role.STUDENT);
        bob = person(2L, Role.STUDENT);
        outsider = person(3L, Role.STUDENT);
        supervisor = person(20L, Role.SUPERVISOR);
        otherSupervisor = person(21L, Role.SUPERVISOR);
        group = new StudentGroup(Track.THESIS, "Spring 2027", alice);
        ReflectionTestUtils.setField(group, "id", 10L);

        for (AppUser u : List.of(alice, bob, outsider, supervisor, otherSupervisor)) {
            when(users.findById(u.getId())).thenReturn(Optional.of(u));
        }
        when(entityManager.find(AppUser.class, 20L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(supervisor);
        when(groups.findById(10L)).thenReturn(Optional.of(group));
        when(groups.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(members.findByGroupIdAndActiveTrue(10L))
                .thenReturn(List.of(new GroupMember(group, alice), new GroupMember(group, bob)));
        when(allocation.getSupervisor()).thenReturn(supervisor);
        when(allocations.findByGroupIdAndStatus(10L, Allocation.Status.ACTIVE)).thenReturn(List.of(allocation));
        when(slots.save(any(MeetingSlot.class))).thenAnswer(i -> i.getArgument(0));
        when(meetings.save(any(Meeting.class))).thenAnswer(i -> i.getArgument(0));
        when(meetings.saveAndFlush(any(Meeting.class))).thenAnswer(i -> {
            Meeting m = i.getArgument(0);
            long id = 900;
            for (var action : m.getActions()) {
                ReflectionTestUtils.setField(action, "id", ++id);
            }
            return m;
        });
    }

    private AppUser person(long id, Role role) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, role, "pw", null);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private MeetingSlot slot(long id, AppUser owner, LocalDateTime start) {
        MeetingSlot s = new MeetingSlot(owner, start, start.plusMinutes(30), "UB80601", NOW.minusDays(1));
        ReflectionTestUtils.setField(s, "id", id);
        when(slots.findByIdForUpdate(id)).thenReturn(Optional.of(s));
        return s;
    }

    private Meeting meeting(long id, MeetingSlot slot) {
        Meeting m = new Meeting(slot, group, "Discuss chapter 2", alice, NOW.minusDays(1));
        ReflectionTestUtils.setField(m, "id", id);
        when(meetings.findById(id)).thenReturn(Optional.of(m));
        return m;
    }

    private void assertStatus(int expected, Executable call) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, call).getStatusCode().value());
    }

    private List<NotificationRequestedEvent> notifications() {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(events, atLeastOnce()).publishEvent(captor.capture());
        return captor.getAllValues().stream().map(NotificationRequestedEvent.class::cast).toList();
    }

    // ---- slots ----

    @Test
    void supervisorPublishesASlot() {
        SlotView view = service.publishSlot(20L, new SlotRequest(NOW.plusDays(2), 45, "  UB80601 "));
        assertEquals(NOW.plusDays(2).plusMinutes(45), view.endsAt());
        assertEquals("UB80601", view.location());
        verify(slots).overlapsForSupervisor(20L, NOW.plusDays(2), NOW.plusDays(2).plusMinutes(45));
    }

    @Test
    void aSlotMustStartInTheFuture() {
        assertStatus(400, () -> service.publishSlot(20L, new SlotRequest(NOW, 30, "Room")));
        verify(slots, never()).save(any());
    }

    @Test
    void overlappingSlotsAreRefused() {
        when(slots.overlapsForSupervisor(anyLong(), any(), any())).thenReturn(true);
        assertStatus(409, () -> service.publishSlot(20L, new SlotRequest(NOW.plusDays(2), 30, "Room")));
        verify(slots, never()).save(any());
    }

    @Test
    void aFreeSlotCanBeWithdrawnButABookedOneCannot() {
        MeetingSlot free = slot(1L, supervisor, NOW.plusDays(2));
        service.withdrawSlot(20L, 1L);
        assertEquals(MeetingSlotStatus.WITHDRAWN, free.getStatus());

        MeetingSlot booked = slot(2L, supervisor, NOW.plusDays(3));
        when(meetings.existsBySlot_IdAndStatusNot(2L, MeetingStatus.CANCELLED)).thenReturn(true);
        assertStatus(409, () -> service.withdrawSlot(20L, 2L));
        assertEquals(MeetingSlotStatus.OPEN, booked.getStatus());
    }

    @Test
    void aSupervisorCannotWithdrawSomeoneElsesSlot() {
        slot(1L, otherSupervisor, NOW.plusDays(2));
        assertStatus(403, () -> service.withdrawSlot(20L, 1L));
    }

    // ---- booking ----

    @Test
    void aMemberBooksAFreeSlotAndTheSupervisorAndTeammatesAreTold() {
        slot(1L, supervisor, NOW.plusDays(2));
        MeetingView view = service.book(1L, 10L, new BookRequest(1L, " Discuss chapter 2 "));
        assertEquals(MeetingStatus.BOOKED, view.status());
        assertEquals("Discuss chapter 2", view.agenda());
        assertTrue(view.canChange());
        assertFalse(view.minutesDue());
        verify(groups).findByIdForUpdate(10L);

        List<NotificationRequestedEvent> sent = notifications();
        assertEquals(List.of(20L, 2L), sent.stream().map(NotificationRequestedEvent::recipientId).toList());
        assertTrue(sent.stream().allMatch(n -> n.type() == NotificationType.MEETING));
    }

    @Test
    void aBookedSlotCannotBeBookedAgain() {
        slot(1L, supervisor, NOW.plusDays(2));
        when(meetings.existsBySlot_IdAndStatusNot(1L, MeetingStatus.CANCELLED)).thenReturn(true);
        assertStatus(409, () -> service.book(1L, 10L, new BookRequest(1L, "Agenda")));
        verify(meetings, never()).saveAndFlush(any());
    }

    @Test
    void aGroupCannotHaveTwoMeetingsAtTheSameTime() {
        slot(1L, supervisor, NOW.plusDays(2));
        when(meetings.overlapsForGroup(eq(10L), any(), any(), eq(-1L))).thenReturn(true);
        assertStatus(409, () -> service.book(1L, 10L, new BookRequest(1L, "Agenda")));
    }

    @Test
    void pastAndWithdrawnSlotsCannotBeBooked() {
        slot(1L, supervisor, NOW);
        assertStatus(409, () -> service.book(1L, 10L, new BookRequest(1L, "Agenda")));
        slot(2L, supervisor, NOW.plusDays(2)).withdraw();
        assertStatus(409, () -> service.book(1L, 10L, new BookRequest(2L, "Agenda")));
        assertStatus(404, () -> service.book(1L, 10L, new BookRequest(99L, "Agenda")));
    }

    @Test
    void onlyMembersBookAndOnlyWithTheirOwnSupervisors() {
        slot(1L, supervisor, NOW.plusDays(2));
        assertStatus(403, () -> service.book(3L, 10L, new BookRequest(1L, "Agenda")));
        slot(2L, otherSupervisor, NOW.plusDays(2));
        assertStatus(403, () -> service.book(1L, 10L, new BookRequest(2L, "Agenda")));
    }

    @Test
    void aDisbandedGroupCannotBook() {
        slot(1L, supervisor, NOW.plusDays(2));
        group.disband();
        assertStatus(409, () -> service.book(1L, 10L, new BookRequest(1L, "Agenda")));
    }

    // ---- notice period ----

    @Test
    void aMeetingCanBeMovedExactlyAtTheNoticeLimit() {
        meeting(5L, slot(1L, supervisor, NOW.plusHours(24)));
        MeetingSlot target = slot(2L, supervisor, NOW.plusDays(4));
        MeetingView view = service.reschedule(2L, 5L, 2L);
        assertEquals(target.getStartsAt(), view.startsAt());
        verify(meetings).overlapsForGroup(10L, target.getStartsAt(), target.getEndsAt(), 5L);
        assertEquals(List.of(20L, 1L), notifications().stream().map(NotificationRequestedEvent::recipientId).toList());
    }

    @Test
    void insideTheNoticePeriodNothingCanChange() {
        Meeting m = meeting(5L, slot(1L, supervisor, NOW.plusHours(24).minusMinutes(1)));
        slot(2L, supervisor, NOW.plusDays(4));
        assertStatus(409, () -> service.reschedule(1L, 5L, 2L));
        assertStatus(409, () -> service.cancel(1L, 5L, "Sick"));
        assertStatus(409, () -> service.cancel(20L, 5L, "Sick"));
        assertEquals(MeetingStatus.BOOKED, m.getStatus());
        verifyNoInteractions(events);
    }

    @Test
    void reschedulingNeedsAFreeSlotOfTheSameSupervisor() {
        meeting(5L, slot(1L, supervisor, NOW.plusDays(3)));
        assertStatus(400, () -> service.reschedule(1L, 5L, 1L));
        slot(2L, otherSupervisor, NOW.plusDays(4));
        assertStatus(400, () -> service.reschedule(1L, 5L, 2L));
        slot(3L, supervisor, NOW.plusDays(4));
        when(meetings.existsBySlot_IdAndStatusNot(3L, MeetingStatus.CANCELLED)).thenReturn(true);
        assertStatus(409, () -> service.reschedule(1L, 5L, 3L));
        assertStatus(403, () -> service.reschedule(3L, 5L, 3L));
    }

    @Test
    void whenTheGroupCancelsTheSlotStaysOpen() {
        MeetingSlot s = slot(1L, supervisor, NOW.plusDays(3));
        meeting(5L, s);
        MeetingView view = service.cancel(1L, 5L, " Exam week ");
        assertEquals(MeetingStatus.CANCELLED, view.status());
        assertEquals("Exam week", view.cancelReason());
        assertEquals(MeetingSlotStatus.OPEN, s.getStatus());
        assertStatus(409, () -> service.cancel(1L, 5L, "Again"));
    }

    @Test
    void whenTheSupervisorCancelsTheSlotIsWithdrawn() {
        MeetingSlot s = slot(1L, supervisor, NOW.plusDays(3));
        meeting(5L, s);
        service.cancel(20L, 5L, "Conference");
        assertEquals(MeetingSlotStatus.WITHDRAWN, s.getStatus());
        assertEquals(List.of(1L, 2L), notifications().stream().map(NotificationRequestedEvent::recipientId).toList());
    }

    @Test
    void outsidersCannotCancel() {
        meeting(5L, slot(1L, supervisor, NOW.plusDays(3)));
        assertStatus(403, () -> service.cancel(3L, 5L, "Because"));
        assertStatus(403, () -> service.cancel(21L, 5L, "Because"));
    }

    // ---- minutes ----

    @Test
    void minutesCompleteTheMeetingAndActionsBecomeTasks() {
        meeting(5L, slot(1L, supervisor, NOW.minusHours(1)));
        LocalDate due = NOW.toLocalDate().plusDays(7);
        MeetingView view = service.recordMinutes(20L, 5L, new MinutesRequest(" Agreed on scope. ", List.of(
                new ActionInput(" Rewrite the introduction ", 2L, due), new ActionInput("Book the lab", null, null))));
        assertEquals(MeetingStatus.COMPLETED, view.status());
        assertEquals("Agreed on scope.", view.minutes());
        assertEquals(2, view.actions().size());
        verify(milestones).addGeneratedTask(eq(10L), isNull(), eq("Rewrite the introduction"), anyString(), eq(due),
                eq(2L), eq(TaskSource.MEETING_ACTION), eq("meeting-action-901"), eq(20L));
        verify(milestones).addGeneratedTask(eq(10L), isNull(), eq("Book the lab"), anyString(), isNull(),
                isNull(), eq(TaskSource.MEETING_ACTION), eq("meeting-action-902"), eq(20L));
        assertStatus(409, () -> service.recordMinutes(20L, 5L, new MinutesRequest("Second time", null)));
    }

    @Test
    void minutesWaitUntilTheMeetingStartsAndBelongToItsSupervisor() {
        meeting(5L, slot(1L, supervisor, NOW.plusMinutes(1)));
        assertStatus(409, () -> service.recordMinutes(20L, 5L, new MinutesRequest("Early", null)));
        assertStatus(403, () -> service.recordMinutes(21L, 5L, new MinutesRequest("Not mine", null)));
    }

    @Test
    void actionsNeedAMemberAndASensibleDueDate() {
        meeting(5L, slot(1L, supervisor, NOW.minusHours(1)));
        assertStatus(400, () -> service.recordMinutes(20L, 5L,
                new MinutesRequest("Text", List.of(new ActionInput("Do it", 3L, null)))));
        assertStatus(400, () -> service.recordMinutes(20L, 5L,
                new MinutesRequest("Text", List.of(new ActionInput("Do it", 1L, NOW.toLocalDate().minusDays(1))))));
        verifyNoInteractions(milestones);
    }

    // ---- overviews ----

    @Test
    void membersSeeBookableSlotsAndSupervisorsOnlyTheMeetings() {
        MeetingSlot s = slot(1L, supervisor, NOW.plusDays(2));
        when(slots.findBookable(List.of(20L), NOW)).thenReturn(List.of(s));
        when(allocations.existsByGroupIdAndSupervisorIdAndStatus(10L, 20L, Allocation.Status.ACTIVE)).thenReturn(true);
        GroupMeetingsView mine = service.groupOverview(1L, 10L);
        assertTrue(mine.canBook());
        assertEquals(1, mine.openSlots().size());
        GroupMeetingsView theirs = service.groupOverview(20L, 10L);
        assertFalse(theirs.canBook());
        assertTrue(theirs.openSlots().isEmpty());
        assertStatus(403, () -> service.groupOverview(3L, 10L));
    }

    @Test
    void aFinishedGroupIsToldItsSupervisionIsCompleted() {
        when(allocations.findByGroupIdAndStatus(10L, Allocation.Status.ACTIVE)).thenReturn(List.of());
        when(allocations.findByGroupIdAndStatus(10L, Allocation.Status.COMPLETED))
                .thenReturn(List.of(org.mockito.Mockito.mock(Allocation.class)));
        GroupMeetingsView view = service.groupOverview(1L, 10L);
        assertFalse(view.canBook());
        assertTrue(view.notice().contains("completed"));
    }

    @Test
    void aGroupWithoutASupervisorIsToldWhyItCannotBook() {
        when(allocations.findByGroupIdAndStatus(10L, Allocation.Status.ACTIVE)).thenReturn(List.of());
        GroupMeetingsView view = service.groupOverview(1L, 10L);
        assertFalse(view.canBook());
        assertNotNull(view.notice());
    }

    @Test
    void theSupervisorSeesEachSlotWithItsMeeting() {
        MeetingSlot free = slot(1L, supervisor, NOW.plusDays(2));
        MeetingSlot past = slot(2L, supervisor, NOW.minusHours(1));
        Meeting m = meeting(5L, past);
        when(slots.findBySupervisor_IdAndStatusOrderByStartsAtAsc(20L, MeetingSlotStatus.OPEN))
                .thenReturn(List.of(past, free));
        when(meetings.findBySlot_IdInAndStatusNot(List.of(2L, 1L), MeetingStatus.CANCELLED)).thenReturn(List.of(m));
        List<SlotView> view = service.supervisorOverview(20L).slots();
        assertTrue(view.get(0).meeting().minutesDue());
        assertFalse(view.get(0).meeting().canChange());
        assertEquals(null, view.get(1).meeting());
    }
}
