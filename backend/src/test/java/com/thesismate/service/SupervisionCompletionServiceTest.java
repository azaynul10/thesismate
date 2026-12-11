package com.thesismate.service;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.StudentGroupRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SupervisionCompletionServiceTest {

    private static final String SEMESTER = "Fall 2026";

    @Mock StudentGroupRepository groups;
    @Mock AllocationRepository allocations;
    @Mock GroupMemberRepository members;
    @Mock ApplicationEventPublisher events;

    private SupervisionCompletionService service;
    private StudentGroup group;
    private Allocation main;
    private Allocation co;

    @BeforeEach
    void setUp() {
        service = new SupervisionCompletionService(groups, allocations, members, events);
        AppUser leader = person(1L, "20000001", Role.STUDENT);
        AppUser teammate = person(2L, "20000002", Role.STUDENT);
        AppUser supervisor = person(20L, null, Role.SUPERVISOR);
        AppUser coSupervisor = person(21L, null, Role.SUPERVISOR);
        group = new StudentGroup(Track.THESIS, SEMESTER, leader);
        ReflectionTestUtils.setField(group, "id", 10L);
        main = new Allocation(group, supervisor, SupervisorRole.SUPERVISOR, SEMESTER, null);
        co = new Allocation(group, coSupervisor, SupervisorRole.CO_SUPERVISOR, SEMESTER, null);

        when(groups.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(allocations.findByGroupIdAndStatus(10L, Allocation.Status.ACTIVE)).thenReturn(List.of(main, co));
        when(members.findByGroupIdAndActiveTrue(10L))
                .thenReturn(List.of(new GroupMember(group, leader), new GroupMember(group, teammate)));
    }

    private AppUser person(long id, String studentId, Role role) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, role, "pw", studentId);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    @Test
    void completesEveryActiveAllocationOfTheGroup() {
        int done = service.completeSupervision(10L);
        assertEquals(2, done);
        assertEquals(Allocation.Status.COMPLETED, main.getStatus());
        assertEquals(Allocation.Status.COMPLETED, co.getStatus());
        verify(allocations).saveAll(List.of(main, co));
    }

    @Test
    void studentsAndSupervisorsAreNotified() {
        service.completeSupervision(10L);
        ArgumentCaptor<NotificationRequestedEvent> sent = ArgumentCaptor.forClass(NotificationRequestedEvent.class);
        verify(events, times(4)).publishEvent(sent.capture());
        Set<Long> recipients = sent.getAllValues().stream()
                .map(NotificationRequestedEvent::recipientId)
                .collect(Collectors.toSet());
        assertEquals(Set.of(1L, 2L, 20L, 21L), recipients);
    }

    @Test
    void callingItTwiceDoesNothingTheSecondTime() {
        when(allocations.findByGroupIdAndStatus(10L, Allocation.Status.ACTIVE)).thenReturn(List.of());
        assertEquals(0, service.completeSupervision(10L));
        verify(allocations, never()).saveAll(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void unknownGroupIsNotFound() {
        when(groups.findByIdForUpdate(99L)).thenReturn(Optional.empty());
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.completeSupervision(99L));
        assertEquals(404, ex.getStatusCode().value());
    }

    @Test
    void coordinatorGetsAConflictWhenNothingIsActive() {
        when(allocations.findByGroupIdAndStatus(10L, Allocation.Status.ACTIVE)).thenReturn(List.of());
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.completeForCoordinator(10L));
        assertEquals(409, ex.getStatusCode().value());
    }

    @Test
    void coordinatorCompletionReturnsTheCount() {
        assertEquals(2, service.completeForCoordinator(10L));
    }
}