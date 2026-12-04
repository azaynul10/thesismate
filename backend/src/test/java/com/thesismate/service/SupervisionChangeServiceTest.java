package com.thesismate.service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.Mock;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.SupervisionChangeResponse;
import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionChangeRequest;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.RoleLookupRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.repository.SupervisionChangeRequestRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SupervisionChangeServiceTest {

    private static final String SEMESTER = "Spring 2027";
    private static final SupervisionChangeRequest.Status PENDING_SUPERVISOR =
            SupervisionChangeRequest.Status.PENDING_SUPERVISOR;
    private static final SupervisionChangeRequest.Status PENDING_COORDINATOR =
            SupervisionChangeRequest.Status.PENDING_COORDINATOR;

    @Mock AppUserRepository users;
    @Mock StudentGroupRepository groups;
    @Mock GroupMemberRepository members;
    @Mock SupervisionChangeRequestRepository changes;
    @Mock AllocationRepository allocations;
    @Mock SupervisorCapacityLookup lookup;
    @Mock EntityManager em;
    @Mock ApplicationEventPublisher events;
    @Mock RoleLookupRepository roles;

    private SupervisionChangeService service;
    private AppUser leader;
    private AppUser otherStudent;
    private AppUser currentSupervisor;
    private AppUser newSupervisor;
    private AppUser coordinator;
    private StudentGroup group;
    private Allocation currentAllocation;

    @BeforeEach
    void setUp() {
        service = new SupervisionChangeService(users, groups, members, changes, allocations, lookup, em, events, roles);
        leader = person(1L, "20000001", Role.STUDENT);
        otherStudent = person(2L, "20000002", Role.STUDENT);
        currentSupervisor = person(20L, null, Role.SUPERVISOR);
        newSupervisor = person(21L, null, Role.SUPERVISOR);
        coordinator = person(40L, null, Role.COORDINATOR);
        group = new StudentGroup(Track.THESIS, SEMESTER, leader);
        ReflectionTestUtils.setField(group, "id", 10L);

        SupervisionRequest original = new SupervisionRequest(group, currentSupervisor, SupervisorRole.SUPERVISOR,
                "Our thesis idea", leader, LocalDateTime.now().plusDays(3));
        ReflectionTestUtils.setField(original, "id", 50L);
        currentAllocation = new Allocation(group, currentSupervisor, SupervisorRole.SUPERVISOR, SEMESTER, original);
        ReflectionTestUtils.setField(currentAllocation, "id", 60L);

        when(users.findById(1L)).thenReturn(Optional.of(leader));
        when(users.findById(2L)).thenReturn(Optional.of(otherStudent));
        when(users.findById(20L)).thenReturn(Optional.of(currentSupervisor));
        when(users.findById(21L)).thenReturn(Optional.of(newSupervisor));
        when(users.findById(40L)).thenReturn(Optional.of(coordinator));
        when(groups.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(allocations.findById(60L)).thenReturn(Optional.of(currentAllocation));
        when(lookup.tracksFor(21L)).thenReturn(EnumSet.allOf(Track.class));
        when(lookup.capacityFor(21L, SEMESTER)).thenReturn(2);
        when(members.findByGroupIdAndActiveTrue(10L)).thenReturn(List.of(new GroupMember(group, leader)));
        when(changes.save(any(SupervisionChangeRequest.class))).thenAnswer(i -> i.getArgument(0));
        when(roles.findByRole(Role.COORDINATOR)).thenReturn(List.of(coordinator));
    }

    private AppUser person(long id, String studentId, Role role) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, role, "pw", studentId);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private SupervisionChangeRequest change(SupervisionChangeRequest.Status status) {
        SupervisionChangeRequest c = new SupervisionChangeRequest(
                group, currentAllocation, newSupervisor, "Not a good fit", leader);
        ReflectionTestUtils.setField(c, "id", 70L);
        ReflectionTestUtils.setField(c, "status", status);
        when(changes.findById(70L)).thenReturn(Optional.of(c));
        when(changes.findByIdForUpdate(70L)).thenReturn(Optional.of(c));
        return c;
    }

    private void newSupervisorIsFull() {
        when(allocations.countBySupervisorIdAndSemesterAndStatus(21L, SEMESTER, Allocation.Status.ACTIVE))
                .thenReturn(2L);
    }

    private void assertStatus(int expected, Executable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action);
        assertEquals(expected, ex.getStatusCode().value());
    }

    // ---- asking for a change ----

    @Test
    void leaderCanRequestAChange() {
        SupervisionChangeResponse response = service.create(1L, 10L, 60L, 21L, "Not a good fit");
        verify(changes).save(any(SupervisionChangeRequest.class));
        assertEquals("PENDING_SUPERVISOR", response.status());
        assertEquals(20L, response.currentSupervisorId());
        assertEquals(21L, response.newSupervisorId());
    }

    @Test
    void onlyTheLeaderCanRequestAChange() {
        assertStatus(403, () -> service.create(2L, 10L, 60L, 21L, "Reason"));
    }

    @Test
    void aReasonIsRequiredToRequestAChange() {
        assertStatus(400, () -> service.create(1L, 10L, 60L, 21L, "  "));
    }

    @Test
    void cannotChangeAnotherGroupsSupervisor() {
        StudentGroup other = new StudentGroup(Track.THESIS, SEMESTER, otherStudent);
        ReflectionTestUtils.setField(other, "id", 11L);
        Allocation foreign = new Allocation(other, currentSupervisor, SupervisorRole.SUPERVISOR, SEMESTER, null);
        ReflectionTestUtils.setField(foreign, "id", 61L);
        when(allocations.findById(61L)).thenReturn(Optional.of(foreign));
        assertStatus(400, () -> service.create(1L, 10L, 61L, 21L, "Reason"));
    }

    @Test
    void cannotChangeASupervisorWhoIsNoLongerAssigned() {
        currentAllocation.end();
        assertStatus(409, () -> service.create(1L, 10L, 60L, 21L, "Reason"));
    }

    @Test
    void newSupervisorMustDifferFromTheCurrentOne() {
        assertStatus(400, () -> service.create(1L, 10L, 60L, 20L, "Reason"));
    }

    @Test
    void newSupervisorMustHaveTheSupervisorRole() {
        assertStatus(400, () -> service.create(1L, 10L, 60L, 2L, "Reason"));
    }

    @Test
    void newSupervisorMustTakeTheGroupsTrack() {
        when(lookup.tracksFor(21L)).thenReturn(EnumSet.of(Track.INTERNSHIP));
        assertStatus(400, () -> service.create(1L, 10L, 60L, 21L, "Reason"));
    }

    @Test
    void newSupervisorCannotAlreadyBeOnTheGroup() {
        when(allocations.existsByGroupIdAndSupervisorIdAndStatus(10L, 21L, Allocation.Status.ACTIVE))
                .thenReturn(true);
        assertStatus(409, () -> service.create(1L, 10L, 60L, 21L, "Reason"));
    }

    @Test
    void onlyOneChangeCanBeOpenPerSupervisor() {
        when(changes.existsByAllocationIdAndStatusIn(any(), any())).thenReturn(true);
        assertStatus(409, () -> service.create(1L, 10L, 60L, 21L, "Reason"));
    }

    @Test
    void cannotAskForASupervisorWithNoFreeSlots() {
        newSupervisorIsFull();
        assertStatus(409, () -> service.create(1L, 10L, 60L, 21L, "Reason"));
    }

    // ---- withdrawing ----

    @Test
    void leaderCanWithdrawAnOpenChange() {
        SupervisionChangeRequest c = change(PENDING_SUPERVISOR);
        service.withdraw(1L, 70L);
        assertEquals(SupervisionChangeRequest.Status.WITHDRAWN, c.getStatus());
    }

    @Test
    void leaderCanWithdrawWhileItWaitsForTheCoordinator() {
        SupervisionChangeRequest c = change(PENDING_COORDINATOR);
        service.withdraw(1L, 70L);
        assertEquals(SupervisionChangeRequest.Status.WITHDRAWN, c.getStatus());
    }

    @Test
    void onlyTheLeaderCanWithdraw() {
        change(PENDING_SUPERVISOR);
        assertStatus(403, () -> service.withdraw(2L, 70L));
    }

    @Test
    void aClosedChangeCannotBeWithdrawn() {
        change(SupervisionChangeRequest.Status.APPROVED);
        assertStatus(409, () -> service.withdraw(1L, 70L));
    }

    // ---- the new supervisor agrees or declines ----

    @Test
    void supervisorAcceptMovesTheRequestToTheCoordinator() {
        SupervisionChangeRequest c = change(PENDING_SUPERVISOR);
        service.supervisorAccept(21L, 70L);
        assertEquals(PENDING_COORDINATOR, c.getStatus());
        assertEquals(Allocation.Status.ACTIVE, currentAllocation.getStatus());
    }

    @Test
    void onlyTheProposedSupervisorCanAgree() {
        change(PENDING_SUPERVISOR);
        assertStatus(403, () -> service.supervisorAccept(20L, 70L));
    }

    @Test
    void supervisorCannotAgreeTwice() {
        change(PENDING_COORDINATOR);
        assertStatus(409, () -> service.supervisorAccept(21L, 70L));
    }

    @Test
    void supervisorWithNoFreeSlotsCannotAgree() {
        SupervisionChangeRequest c = change(PENDING_SUPERVISOR);
        newSupervisorIsFull();
        assertStatus(409, () -> service.supervisorAccept(21L, 70L));
        assertEquals(PENDING_SUPERVISOR, c.getStatus());
    }

    @Test
    void supervisorMustGiveAReasonToDecline() {
        change(PENDING_SUPERVISOR);
        assertStatus(400, () -> service.supervisorReject(21L, 70L, " "));
    }

    @Test
    void supervisorDecliningClosesTheRequestAndKeepsTheCurrentSupervisor() {
        SupervisionChangeRequest c = change(PENDING_SUPERVISOR);
        service.supervisorReject(21L, 70L, "I am at my limit");
        assertEquals(SupervisionChangeRequest.Status.REJECTED_BY_SUPERVISOR, c.getStatus());
        assertEquals("I am at my limit", c.getSupervisorResponseReason());
        assertEquals(Allocation.Status.ACTIVE, currentAllocation.getStatus());
    }

    // ---- the coordinator decides ----

    @Test
    void approvalEndsTheOldAllocationAndCreatesTheNewOne() {
        SupervisionChangeRequest c = change(PENDING_COORDINATOR);

        service.approve(40L, 70L);

        assertEquals(Allocation.Status.ENDED, currentAllocation.getStatus());
        assertEquals(SupervisionChangeRequest.Status.APPROVED, c.getStatus());
        ArgumentCaptor<Allocation> saved = ArgumentCaptor.forClass(Allocation.class);
        verify(allocations).save(saved.capture());
        Allocation created = saved.getValue();
        assertEquals(21L, created.getSupervisor().getId());
        assertEquals(SupervisorRole.SUPERVISOR, created.getSupervisorRole());
        assertEquals(Allocation.Status.ACTIVE, created.getStatus());
        assertSame(c, created.getChangeRequest());
    }

    @Test
    void approvalFailsAndKeepsTheCurrentSupervisorWhenTheNewOneIsFull() {
        SupervisionChangeRequest c = change(PENDING_COORDINATOR);
        newSupervisorIsFull();

        assertStatus(409, () -> service.approve(40L, 70L));

        assertEquals(Allocation.Status.ACTIVE, currentAllocation.getStatus());
        assertEquals(PENDING_COORDINATOR, c.getStatus());
        verify(allocations, never()).save(any(Allocation.class));
    }

    @Test
    void approvalNeedsTheSupervisorsAgreementFirst() {
        change(PENDING_SUPERVISOR);
        assertStatus(409, () -> service.approve(40L, 70L));
        verify(allocations, never()).save(any(Allocation.class));
    }

    @Test
    void onlyACoordinatorCanApprove() {
        change(PENDING_COORDINATOR);
        assertStatus(403, () -> service.approve(1L, 70L));
    }

    @Test
    void approvalFailsIfTheCurrentAssignmentAlreadyEnded() {
        change(PENDING_COORDINATOR);
        currentAllocation.end();
        assertStatus(409, () -> service.approve(40L, 70L));
        verify(allocations, never()).save(any(Allocation.class));
    }

    @Test
    void approvalFailsIfTheNewSupervisorJoinedTheGroupMeanwhile() {
        change(PENDING_COORDINATOR);
        when(allocations.existsByGroupIdAndSupervisorIdAndStatus(10L, 21L, Allocation.Status.ACTIVE))
                .thenReturn(true);
        assertStatus(409, () -> service.approve(40L, 70L));
        assertEquals(Allocation.Status.ACTIVE, currentAllocation.getStatus());
    }

    @Test
    void approvalLocksTheNewSupervisorBeforeTheGroup() {
        change(PENDING_COORDINATOR);
        service.approve(40L, 70L);
        verify(em).find(AppUser.class, 21L, LockModeType.PESSIMISTIC_WRITE);
    }

    @Test
    void coordinatorMustGiveAReasonToReject() {
        change(PENDING_COORDINATOR);
        assertStatus(400, () -> service.coordinatorReject(40L, 70L, ""));
    }

    @Test
    void coordinatorRejectionKeepsTheCurrentSupervisor() {
        SupervisionChangeRequest c = change(PENDING_COORDINATOR);
        service.coordinatorReject(40L, 70L, "Not enough justification");
        assertEquals(SupervisionChangeRequest.Status.REJECTED_BY_COORDINATOR, c.getStatus());
        assertEquals("Not enough justification", c.getCoordinatorDecisionReason());
        assertEquals(Allocation.Status.ACTIVE, currentAllocation.getStatus());
        verify(allocations, never()).save(any(Allocation.class));
    }

    // ---- lists ----

    @Test
    void membersSeeTheirGroupsChangeRequests() {
        SupervisionChangeRequest c = change(PENDING_SUPERVISOR);
        when(changes.findByGroupIdOrderByCreatedAtDesc(10L)).thenReturn(List.of(c));
        assertEquals(1, service.getGroupChanges(1L, 10L).size());
    }

    @Test
    void nonMembersCannotSeeAGroupsChangeRequests() {
        assertStatus(403, () -> service.getGroupChanges(2L, 10L));
    }

    @Test
    void supervisorSeesOnlyRequestsWaitingForThem() {
        SupervisionChangeRequest c = change(PENDING_SUPERVISOR);
        when(changes.findByNewSupervisorIdAndStatusOrderByCreatedAtAsc(21L, PENDING_SUPERVISOR))
                .thenReturn(List.of(c));
        assertEquals(1, service.getPendingForSupervisor(21L).size());
    }

    @Test
    void coordinatorSeesRequestsWaitingForADecision() {
        SupervisionChangeRequest c = change(PENDING_COORDINATOR);
        when(changes.findByStatusOrderByCreatedAtAsc(PENDING_COORDINATOR)).thenReturn(List.of(c));
        assertEquals(1, service.getPendingForCoordinator().size());
    }

    // ---- notifications (F10) ----

    private List<Long> notifiedRecipients() {
        ArgumentCaptor<NotificationRequestedEvent> captor = ArgumentCaptor.forClass(NotificationRequestedEvent.class);
        verify(events, atLeastOnce()).publishEvent(captor.capture());
        return captor.getAllValues().stream().map(NotificationRequestedEvent::recipientId).toList();
    }

    @Test
    void askingForAChangeNotifiesTheNewSupervisor() {
        service.create(1L, 10L, 60L, 21L, "Not a good fit");
        assertEquals(List.of(21L), notifiedRecipients());
    }

    @Test
    void theSupervisorsAgreementNotifiesTheCoordinatorAndTheGroup() {
        change(PENDING_SUPERVISOR);
        service.supervisorAccept(21L, 70L);
        List<Long> recipients = notifiedRecipients();
        assertTrue(recipients.contains(40L));
        assertTrue(recipients.contains(1L));
    }

    @Test
    void theSupervisorsRefusalNotifiesTheGroup() {
        change(PENDING_SUPERVISOR);
        service.supervisorReject(21L, 70L, "I am at my limit");
        assertEquals(List.of(1L), notifiedRecipients());
    }

    @Test
    void approvalNotifiesTheGroupAndBothSupervisors() {
        change(PENDING_COORDINATOR);
        service.approve(40L, 70L);
        List<Long> recipients = notifiedRecipients();
        assertTrue(recipients.contains(1L));
        assertTrue(recipients.contains(21L));
        assertTrue(recipients.contains(20L));
    }

    @Test
    void aFailedApprovalNotifiesNobody() {
        change(PENDING_COORDINATOR);
        newSupervisorIsFull();
        assertStatus(409, () -> service.approve(40L, 70L));
        verify(events, never()).publishEvent(any(Object.class));
    }
}