package com.thesismate.service;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.ApprovePlacementRequest;
import com.thesismate.dto.NewCompanyRequest;
import com.thesismate.dto.PlacementRequest;
import com.thesismate.dto.PlacementView;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.Company;
import com.thesismate.model.GroupMember;
import com.thesismate.model.PlacementApplication;
import com.thesismate.model.PlacementDecisionLog;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.CompanyRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.PlacementApplicationRepository;
import com.thesismate.repository.PlacementDecisionLogRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.repository.SupervisionRequestRepository;

import jakarta.persistence.EntityManager;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PlacementServiceTest {

    private static final String SEMESTER = "Spring 2027";
    private static final LocalDate START = LocalDate.of(2027, 1, 10);

    @Mock PlacementApplicationRepository applications;
    @Mock PlacementDecisionLogRepository logs;
    @Mock CompanyRepository companies;
    @Mock AppUserRepository users;
    @Mock GroupMemberRepository members;
    @Mock StudentGroupRepository groups;
    @Mock AllocationRepository allocations;
    @Mock SupervisionRequestRepository requests;
    @Mock SupervisorCapacityLookup lookup;
    @Mock EntityManager em;

    private PlacementService service;
    private AppUser intern;
    private AppUser chair;
    private AppUser faculty;
    private StudentGroup group;
    private Company approvedCompany;

    @BeforeEach
    void setUp() {
        service = new PlacementService(applications, logs, companies, users, members, groups, allocations,
                requests, lookup, em);
        intern = person(1L, Role.STUDENT, "20000004");
        chair = person(3L, Role.CHAIRPERSON, null);
        faculty = person(20L, Role.SUPERVISOR, null);
        group = new StudentGroup(Track.INTERNSHIP, SEMESTER, intern);
        ReflectionTestUtils.setField(group, "id", 10L);
        approvedCompany = new Company("Padma Soft Ltd", null, "Dhaka", "Software", "Apps", true, null);
        ReflectionTestUtils.setField(approvedCompany, "id", 7L);

        when(users.findById(1L)).thenReturn(Optional.of(intern));
        when(users.findById(3L)).thenReturn(Optional.of(chair));
        when(users.findById(20L)).thenReturn(Optional.of(faculty));
        when(members.findByMemberIdAndActiveTrue(1L)).thenReturn(Optional.of(new GroupMember(group, intern)));
        when(members.countByGroupIdAndActiveTrue(10L)).thenReturn(1L);
        when(companies.findById(7L)).thenReturn(Optional.of(approvedCompany));
        when(companies.save(any(Company.class))).thenAnswer(i -> i.getArgument(0));
        when(applications.save(any(PlacementApplication.class))).thenAnswer(i -> i.getArgument(0));
        when(groups.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(lookup.tracksFor(20L)).thenReturn(EnumSet.of(Track.INTERNSHIP));
        when(lookup.capacityFor(20L, SEMESTER)).thenReturn(2);
    }

    private AppUser person(long id, Role role, String studentId) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, role, "pw", studentId);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private PlacementRequest fromList(Long companyId) {
        return new PlacementRequest(companyId, null, "Backend intern", START, START.plusMonths(3),
                "Rahim Uddin", "Engineering Manager", "rahim@padmasoft.test", null);
    }

    private PlacementRequest proposing(String name) {
        return new PlacementRequest(null, new NewCompanyRequest(name, null, "Uttara, Dhaka", "Fintech",
                "Payment apps"), "Backend intern", START, START.plusMonths(3),
                "Rahim Uddin", null, "rahim@new.test", null);
    }

    private PlacementApplication pendingApplication(Company company) {
        PlacementApplication app = new PlacementApplication(intern, group, company, "Backend intern", START,
                START.plusMonths(3), "Rahim Uddin", null, "rahim@padmasoft.test", null);
        ReflectionTestUtils.setField(app, "id", 50L);
        when(applications.findById(50L)).thenReturn(Optional.of(app));
        return app;
    }

    private void assertStatus(int expected, Executable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action);
        assertEquals(expected, ex.getStatusCode().value());
    }

    // ---- submit ----

    @Test
    void internAppliesToAnApprovedCompanyAndItIsLogged() {
        PlacementView view = service.submit(1L, fromList(7L));
        assertEquals("PENDING", view.status());
        assertEquals("Padma Soft Ltd", view.company().name());
        ArgumentCaptor<PlacementDecisionLog> log = ArgumentCaptor.forClass(PlacementDecisionLog.class);
        verify(logs).save(log.capture());
        assertEquals(PlacementDecisionLog.Action.SUBMITTED, log.getValue().getAction());
    }

    @Test
    void proposedCompanyIsSavedAsNotApproved() {
        service.submit(1L, proposing("Karnaphuli Fintech"));
        ArgumentCaptor<Company> saved = ArgumentCaptor.forClass(Company.class);
        verify(companies).save(saved.capture());
        assertFalse(saved.getValue().isApproved());
        assertEquals(intern, saved.getValue().getProposedBy());
    }

    @Test
    void mustChooseExactlyOneCompanySource() {
        PlacementRequest both = new PlacementRequest(7L, new NewCompanyRequest("X", null, "a", "b", "c"),
                "Intern", START, START.plusMonths(3), "R", null, "r@x.test", null);
        assertStatus(400, () -> service.submit(1L, both));
        PlacementRequest neither = new PlacementRequest(null, null, "Intern", START, START.plusMonths(3),
                "R", null, "r@x.test", null);
        assertStatus(400, () -> service.submit(1L, neither));
    }

    @Test
    void duplicateCompanyNameIsRejected() {
        when(companies.existsByNameIgnoreCase("padma soft ltd")).thenReturn(true);
        assertStatus(409, () -> service.submit(1L, proposing("padma soft ltd")));
    }

    @Test
    void unapprovedCompanyCannotBePickedFromTheList() {
        Company proposed = new Company("Pending Co", null, "a", "b", "c", false, intern);
        ReflectionTestUtils.setField(proposed, "id", 8L);
        when(companies.findById(8L)).thenReturn(Optional.of(proposed));
        assertStatus(400, () -> service.submit(1L, fromList(8L)));
    }

    @Test
    void onlyOneActiveApplicationPerStudent() {
        when(applications.existsByStudentIdAndStatusIn(any(), anyCollection())).thenReturn(true);
        assertStatus(409, () -> service.submit(1L, fromList(7L)));
        verify(applications, never()).save(any());
    }

    @Test
    void groupMustBeOnTheInternshipTrack() {
        ReflectionTestUtils.setField(group, "track", Track.PROJECT);
        assertStatus(409, () -> service.submit(1L, fromList(7L)));
    }

    @Test
    void studentWithoutAGroupCannotApply() {
        when(members.findByMemberIdAndActiveTrue(1L)).thenReturn(Optional.empty());
        assertStatus(409, () -> service.submit(1L, fromList(7L)));
    }

    @Test
    void endDateMustBeAfterStartDate() {
        PlacementRequest bad = new PlacementRequest(7L, null, "Intern", START, START, "R", null, "r@x.test", null);
        assertStatus(400, () -> service.submit(1L, bad));
    }

    @Test
    void onlyThePendingOwnerCanWithdraw() {
        PlacementApplication app = pendingApplication(approvedCompany);
        assertStatus(403, () -> service.withdraw(3L, 50L));
        service.withdraw(1L, 50L);
        assertEquals(PlacementApplication.Status.WITHDRAWN, app.getStatus());
        assertStatus(409, () -> service.withdraw(1L, 50L));
    }

    // ---- chairperson ----

    @Test
    void approvalAssignsTheInternalSupervisorThroughAnAllocation() {
        PlacementApplication app = pendingApplication(approvedCompany);

        PlacementView view = service.approve(3L, 50L,
                new ApprovePlacementRequest(20L, SupervisorRole.SUPERVISOR, "Good fit"));

        assertEquals("APPROVED", view.status());
        assertEquals("User 20", view.internalSupervisorName());
        assertEquals(chair, app.getDecidedBy());
        ArgumentCaptor<SupervisionRequest> assignment = ArgumentCaptor.forClass(SupervisionRequest.class);
        verify(requests).save(assignment.capture());
        assertEquals(SupervisionRequest.Status.ACCEPTED, assignment.getValue().getStatus());
        verify(allocations).save(any(Allocation.class));
    }

    @Test
    void approvingAProposalAddsTheCompanyToTheList() {
        Company proposed = new Company("Karnaphuli Fintech", null, "a", "b", "c", false, intern);
        pendingApplication(proposed);
        service.approve(3L, 50L, new ApprovePlacementRequest(20L, SupervisorRole.SUPERVISOR, null));
        assertTrue(proposed.isApproved());
    }

    @Test
    void fullSupervisorCannotBeAssigned() {
        PlacementApplication app = pendingApplication(approvedCompany);
        when(allocations.countBySupervisorIdAndSemesterAndStatus(20L, SEMESTER, Allocation.Status.ACTIVE))
                .thenReturn(2L);
        assertStatus(409, () -> service.approve(3L, 50L,
                new ApprovePlacementRequest(20L, SupervisorRole.SUPERVISOR, null)));
        assertEquals(PlacementApplication.Status.PENDING, app.getStatus());
        verify(allocations, never()).save(any());
    }

    @Test
    void supervisorMustTakeTheInternshipTrack() {
        pendingApplication(approvedCompany);
        when(lookup.tracksFor(20L)).thenReturn(EnumSet.of(Track.THESIS));
        assertStatus(400, () -> service.approve(3L, 50L,
                new ApprovePlacementRequest(20L, SupervisorRole.SUPERVISOR, null)));
    }

    @Test
    void assigneeMustBeASupervisor() {
        pendingApplication(approvedCompany);
        assertStatus(400, () -> service.approve(3L, 50L,
                new ApprovePlacementRequest(1L, SupervisorRole.SUPERVISOR, null)));
    }

    @Test
    void rejectNeedsAReasonAndIsLogged() {
        PlacementApplication app = pendingApplication(approvedCompany);
        assertStatus(400, () -> service.reject(3L, 50L, " "));

        service.reject(3L, 50L, "Dates overlap with the semester");

        assertEquals(PlacementApplication.Status.REJECTED, app.getStatus());
        assertEquals("Dates overlap with the semester", app.getDecisionReason());
        ArgumentCaptor<PlacementDecisionLog> log = ArgumentCaptor.forClass(PlacementDecisionLog.class);
        verify(logs).save(log.capture());
        assertEquals(PlacementDecisionLog.Action.REJECTED, log.getValue().getAction());
    }

    @Test
    void decidedApplicationCannotBeDecidedAgain() {
        pendingApplication(approvedCompany);
        service.reject(3L, 50L, "No");
        assertStatus(409, () -> service.approve(3L, 50L,
                new ApprovePlacementRequest(20L, SupervisorRole.SUPERVISOR, null)));
    }
}
