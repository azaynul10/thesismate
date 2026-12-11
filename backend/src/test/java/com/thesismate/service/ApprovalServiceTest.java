package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.ApprovalItemView;
import com.thesismate.dto.DecisionRequest;
import com.thesismate.dto.DecisionView;
import com.thesismate.dto.DefenseApprovalView;
import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.DefenseApproval;
import com.thesismate.model.GroupMember;
import com.thesismate.model.LatePolicy;
import com.thesismate.model.Phase;
import com.thesismate.model.Report;
import com.thesismate.model.ReportDecision;
import com.thesismate.model.ReportStatus;
import com.thesismate.model.ReportVersion;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SubmissionWindow;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.DefenseApprovalRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.ReportDecisionRepository;
import com.thesismate.repository.ReportRepository;
import com.thesismate.repository.ReportVersionRepository;
import com.thesismate.repository.SubmissionWindowRepository;
import com.thesismate.service.GroupAccessService.Access;
import com.thesismate.service.GroupAccessService.Viewer;

/** F13: approval state machine, decision log and defense list cut-off, with mocked repositories. */
class ApprovalServiceTest {

    private static final Long USER = 5L;
    private static final Long GROUP = 3L;
    private static final Long REPORT = 11L;
    private static final Long VERSION = 77L;

    private ReportRepository reports;
    private ReportVersionRepository versions;
    private ReportDecisionRepository decisions;
    private DefenseApprovalRepository defenseApprovals;
    private SubmissionWindowRepository windows;
    private AllocationRepository allocations;
    private GroupMemberRepository members;
    private GroupAccessService access;
    private ApplicationEventPublisher events;
    private ApprovalService service;

    private StudentGroup group;
    private Report report;
    private ReportVersion version;
    private AppUser supervisor;
    private AppUser coordinator;
    private AppUser chairperson;
    private AppUser student;

    private static Clock at(String instant) {
        return Clock.fixed(Instant.parse(instant), ZoneId.of("UTC"));
    }

    @BeforeEach
    void setUp() {
        reports = mock(ReportRepository.class);
        versions = mock(ReportVersionRepository.class);
        decisions = mock(ReportDecisionRepository.class);
        defenseApprovals = mock(DefenseApprovalRepository.class);
        windows = mock(SubmissionWindowRepository.class);
        allocations = mock(AllocationRepository.class);
        members = mock(GroupMemberRepository.class);
        access = mock(GroupAccessService.class);
        events = mock(ApplicationEventPublisher.class);
        buildService(at("2026-12-10T10:00:00Z"));

        group = mock(StudentGroup.class);
        when(group.getId()).thenReturn(GROUP);
        when(group.getTrack()).thenReturn(Track.THESIS);
        when(group.getSemester()).thenReturn("Fall 2026");
        when(group.getStatus()).thenReturn(StudentGroup.Status.ACTIVE);

        report = new Report(group, Phase.FINAL);
        version = mock(ReportVersion.class);
        when(version.getId()).thenReturn(VERSION);
        when(version.getVersionNo()).thenReturn(2);

        supervisor = new AppUser("sup@x.com", "Dr Sup", Role.SUPERVISOR, "pw", null);
        coordinator = new AppUser("coord@x.com", "Dr Coord", Role.COORDINATOR, "pw", null);
        chairperson = new AppUser("chair@x.com", "Dr Chair", Role.CHAIRPERSON, "pw", null);
        student = new AppUser("stu@x.com", "Stu Dent", Role.STUDENT, "pw", "20101001");

        when(reports.findById(REPORT)).thenReturn(Optional.of(report));
        when(versions.findFirstByReport_IdOrderByVersionNoDesc(any())).thenReturn(Optional.of(version));
        when(decisions.save(any(ReportDecision.class))).thenAnswer(i -> i.getArgument(0));
        when(defenseApprovals.save(any(DefenseApproval.class))).thenAnswer(i -> i.getArgument(0));
        when(members.findByGroupIdAndActiveTrue(GROUP)).thenReturn(List.of());
    }

    private void buildService(Clock clock) {
        service = new ApprovalService(reports, versions, decisions, defenseApprovals, windows, allocations,
                members, access, events, clock, g -> { });
    }

    private void actAs(AppUser user) {
        when(access.requireUser(USER)).thenReturn(user);
    }

    private void actAsAllocatedSupervisor() {
        actAs(supervisor);
        when(access.requireAllocatedSupervisor(USER, GROUP)).thenReturn(new Access(supervisor, group, Viewer.SUPERVISOR));
    }

    private void actAsUnrelatedUser(AppUser user) {
        actAs(user);
        when(access.requireAllocatedSupervisor(USER, GROUP))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "no"));
    }

    private static HttpStatus statusOf(ResponseStatusException e) {
        return HttpStatus.valueOf(e.getStatusCode().value());
    }

    private static DecisionRequest request(ReportStatus decision, String reason) {
        return new DecisionRequest(decision, reason, null);
    }

    private ResponseStatusException decideFails(ReportStatus decision, String reason) {
        return assertThrows(ResponseStatusException.class,
                () -> service.decide(USER, REPORT, request(decision, reason)));
    }

    // ---- supervisor level ----

    @Test
    void supervisorApprovesSubmittedReportAndLogsReason() {
        actAsAllocatedSupervisor();
        DecisionView view = service.decide(USER, REPORT, request(ReportStatus.SUPERVISOR_APPROVED, "  Good work "));
        assertEquals(ReportStatus.SUPERVISOR_APPROVED, report.getStatus());
        assertEquals(ReportStatus.SUBMITTED, view.fromStatus());
        assertEquals(ReportStatus.SUPERVISOR_APPROVED, view.toStatus());
        assertEquals("Good work", view.reason());
        assertEquals("Dr Sup", view.decidedByName());
        assertEquals(VERSION, view.versionId());
        verify(decisions).save(any(ReportDecision.class));
        verify(reports).save(report);
    }

    @Test
    void supervisorApprovalLocksTheVersionAndTheReport() {
        actAsAllocatedSupervisor();
        service.decide(USER, REPORT, request(ReportStatus.SUPERVISOR_APPROVED, "ok"));
        verify(version).lock();
        verify(versions).save(version);
        assertTrue(report.isLocked());
    }

    @Test
    void supervisorCanRequestRevision() {
        actAsAllocatedSupervisor();
        service.decide(USER, REPORT, request(ReportStatus.REVISION_REQUIRED, "Fix chapter 3"));
        assertEquals(ReportStatus.REVISION_REQUIRED, report.getStatus());
        verify(version, never()).lock();
    }

    @Test
    void supervisorCanReject() {
        actAsAllocatedSupervisor();
        service.decide(USER, REPORT, request(ReportStatus.REJECTED, "Not acceptable"));
        assertEquals(ReportStatus.REJECTED, report.getStatus());
    }

    @Test
    void supervisorCannotGiveCommitteeApproval() {
        actAsAllocatedSupervisor();
        assertEquals(HttpStatus.CONFLICT, statusOf(decideFails(ReportStatus.COMMITTEE_APPROVED, "skip")));
        assertEquals(ReportStatus.SUBMITTED, report.getStatus());
        verify(decisions, never()).save(any());
    }

    @Test
    void supervisorCannotMoveBackToSubmittedOrDraft() {
        actAsAllocatedSupervisor();
        assertEquals(HttpStatus.CONFLICT, statusOf(decideFails(ReportStatus.SUBMITTED, "x")));
        assertEquals(HttpStatus.CONFLICT, statusOf(decideFails(ReportStatus.DRAFT, "x")));
    }

    @Test
    void notAllocatedSupervisorIsForbidden() {
        actAsUnrelatedUser(supervisor);
        assertEquals(HttpStatus.FORBIDDEN, statusOf(decideFails(ReportStatus.SUPERVISOR_APPROVED, "ok")));
        assertEquals(ReportStatus.SUBMITTED, report.getStatus());
        verify(decisions, never()).save(any());
    }

    @Test
    void studentCannotDecide() {
        actAsUnrelatedUser(student);
        assertEquals(HttpStatus.FORBIDDEN, statusOf(decideFails(ReportStatus.SUPERVISOR_APPROVED, "ok")));
    }

    @Test
    void coordinatorCannotActAtSupervisorLevel() {
        actAsUnrelatedUser(coordinator);
        assertEquals(HttpStatus.FORBIDDEN, statusOf(decideFails(ReportStatus.SUPERVISOR_APPROVED, "ok")));
    }

    // ---- committee level ----

    @Test
    void coordinatorGivesCommitteeApproval() {
        report.changeStatus(ReportStatus.SUPERVISOR_APPROVED);
        actAs(coordinator);
        DecisionView view = service.decide(USER, REPORT, request(ReportStatus.COMMITTEE_APPROVED, "Approved"));
        assertEquals(ReportStatus.COMMITTEE_APPROVED, report.getStatus());
        assertEquals(ReportStatus.SUPERVISOR_APPROVED, view.fromStatus());
        verify(version).lock();
    }

    @Test
    void chairpersonCanAlsoDecideAsCommittee() {
        report.changeStatus(ReportStatus.SUPERVISOR_APPROVED);
        actAs(chairperson);
        service.decide(USER, REPORT, request(ReportStatus.COMMITTEE_APPROVED, "Approved"));
        assertEquals(ReportStatus.COMMITTEE_APPROVED, report.getStatus());
    }

    @Test
    void committeeCanSendBackForRevisionAndReject() {
        report.changeStatus(ReportStatus.SUPERVISOR_APPROVED);
        actAs(coordinator);
        service.decide(USER, REPORT, request(ReportStatus.REVISION_REQUIRED, "More analysis"));
        assertEquals(ReportStatus.REVISION_REQUIRED, report.getStatus());

        report.changeStatus(ReportStatus.SUPERVISOR_APPROVED);
        service.decide(USER, REPORT, request(ReportStatus.REJECTED, "Not suitable"));
        assertEquals(ReportStatus.REJECTED, report.getStatus());
    }

    @Test
    void supervisorCannotDecideAtCommitteeLevel() {
        report.changeStatus(ReportStatus.SUPERVISOR_APPROVED);
        actAs(supervisor);
        assertEquals(HttpStatus.FORBIDDEN, statusOf(decideFails(ReportStatus.COMMITTEE_APPROVED, "ok")));
        assertEquals(ReportStatus.SUPERVISOR_APPROVED, report.getStatus());
    }

    @Test
    void committeeCannotJumpBackToSupervisorApprovedOrSubmitted() {
        report.changeStatus(ReportStatus.SUPERVISOR_APPROVED);
        actAs(coordinator);
        assertEquals(HttpStatus.CONFLICT, statusOf(decideFails(ReportStatus.SUPERVISOR_APPROVED, "x")));
        assertEquals(HttpStatus.CONFLICT, statusOf(decideFails(ReportStatus.SUBMITTED, "x")));
    }

    // ---- states that cannot be decided ----

    @Test
    void finalAndWaitingStatesRefuseDecisions() {
        actAs(coordinator);
        for (ReportStatus s : List.of(ReportStatus.DRAFT, ReportStatus.REVISION_REQUIRED,
                ReportStatus.COMMITTEE_APPROVED, ReportStatus.REJECTED)) {
            report.changeStatus(s);
            assertEquals(HttpStatus.CONFLICT, statusOf(decideFails(ReportStatus.COMMITTEE_APPROVED, "x")), s.name());
        }
        verify(decisions, never()).save(any());
    }

    // ---- input rules ----

    @Test
    void reasonIsRequired() {
        actAsAllocatedSupervisor();
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(decideFails(ReportStatus.SUPERVISOR_APPROVED, "   ")));
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(decideFails(ReportStatus.SUPERVISOR_APPROVED, null)));
        verify(decisions, never()).save(any());
    }

    @Test
    void reasonLongerThan1000CharactersIsRefused() {
        actAsAllocatedSupervisor();
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(decideFails(ReportStatus.SUPERVISOR_APPROVED, "a".repeat(1001))));
    }

    @Test
    void decisionIsRequired() {
        actAsAllocatedSupervisor();
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(decideFails(null, "ok")));
    }

    @Test
    void unknownReportIsNotFound() {
        actAsAllocatedSupervisor();
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.decide(USER, 999L, request(ReportStatus.SUPERVISOR_APPROVED, "ok")));
        assertEquals(HttpStatus.NOT_FOUND, statusOf(e));
    }

    @Test
    void staleVersionIsConflict() {
        actAsAllocatedSupervisor();
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.decide(USER, REPORT, new DecisionRequest(ReportStatus.SUPERVISOR_APPROVED, "ok", 5L)));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
        assertEquals(ReportStatus.SUBMITTED, report.getStatus());
    }

    @Test
    void matchingVersionIdIsAccepted() {
        actAsAllocatedSupervisor();
        service.decide(USER, REPORT, new DecisionRequest(ReportStatus.SUPERVISOR_APPROVED, "ok", VERSION));
        assertEquals(ReportStatus.SUPERVISOR_APPROVED, report.getStatus());
    }

    @Test
    void reportWithoutVersionIsConflict() {
        actAsAllocatedSupervisor();
        when(versions.findFirstByReport_IdOrderByVersionNoDesc(any())).thenReturn(Optional.empty());
        assertEquals(HttpStatus.CONFLICT, statusOf(decideFails(ReportStatus.SUPERVISOR_APPROVED, "ok")));
    }

    @Test
    void inactiveGroupIsConflict() {
        actAsAllocatedSupervisor();
        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.CONFLICT, "inactive"))
                .when(access).requireActive(group);
        assertEquals(HttpStatus.CONFLICT, statusOf(decideFails(ReportStatus.SUPERVISOR_APPROVED, "ok")));
        assertEquals(ReportStatus.SUBMITTED, report.getStatus());
    }

    // ---- notifications ----

    @Test
    void everyGroupMemberIsNotifiedOfTheDecision() {
        actAsAllocatedSupervisor();
        GroupMember m1 = mock(GroupMember.class);
        GroupMember m2 = mock(GroupMember.class);
        AppUser u1 = mock(AppUser.class);
        AppUser u2 = mock(AppUser.class);
        when(u1.getId()).thenReturn(101L);
        when(u2.getId()).thenReturn(102L);
        when(m1.getMember()).thenReturn(u1);
        when(m2.getMember()).thenReturn(u2);
        when(members.findByGroupIdAndActiveTrue(GROUP)).thenReturn(List.of(m1, m2));

        service.decide(USER, REPORT, request(ReportStatus.REVISION_REQUIRED, "Fix it"));

        ArgumentCaptor<NotificationRequestedEvent> captor = ArgumentCaptor.forClass(NotificationRequestedEvent.class);
        verify(events, times(2)).publishEvent(captor.capture());
        assertEquals(List.of(101L, 102L), captor.getAllValues().stream().map(NotificationRequestedEvent::recipientId).toList());
        assertTrue(captor.getValue().message().contains("Fix it"));
    }

    // ---- queue ----

    @Test
    void supervisorQueueHoldsOnlyOwnSubmittedReports() {
        actAs(supervisor);
        Allocation allocation = mock(Allocation.class);
        when(allocation.getGroup()).thenReturn(group);
        when(allocations.findBySupervisorIdAndStatus(USER, Allocation.Status.ACTIVE)).thenReturn(List.of(allocation));
        Report approved = new Report(group, Phase.PRE_THESIS_1);
        approved.changeStatus(ReportStatus.SUPERVISOR_APPROVED);
        when(reports.findByGroup_Id(GROUP)).thenReturn(List.of(report, approved));

        List<ApprovalItemView> queue = service.queue(USER);

        assertEquals(1, queue.size());
        assertEquals(ReportStatus.SUBMITTED, queue.get(0).status());
        assertEquals(Phase.FINAL, queue.get(0).phase());
        assertEquals(VERSION, queue.get(0).latestVersionId());
        assertEquals(2, queue.get(0).latestVersionNo());
    }

    @Test
    void committeeQueueHoldsSupervisorApprovedReports() {
        actAs(coordinator);
        report.changeStatus(ReportStatus.SUPERVISOR_APPROVED);
        when(reports.findByStatusOrderByIdAsc(ReportStatus.SUPERVISOR_APPROVED)).thenReturn(List.of(report));
        List<ApprovalItemView> queue = service.queue(USER);
        assertEquals(1, queue.size());
        assertEquals(GROUP, queue.get(0).groupId());
    }

    @Test
    void studentHasNoQueue() {
        actAs(student);
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.queue(USER));
        assertEquals(HttpStatus.FORBIDDEN, statusOf(e));
    }

    // ---- decision log ----

    @Test
    void groupReaderSeesTheLog() {
        actAs(student);
        ReportDecision d = new ReportDecision(report, VERSION, ReportStatus.SUBMITTED,
                ReportStatus.REVISION_REQUIRED, supervisor, "Fix it");
        when(decisions.findByReport_IdOrderByDecidedAtAsc(REPORT)).thenReturn(List.of(d));
        List<DecisionView> log = service.log(USER, REPORT);
        assertEquals(1, log.size());
        assertEquals("Fix it", log.get(0).reason());
        verify(access).requireReadAccess(USER, GROUP);
    }

    @Test
    void outsiderCannotReadTheLog() {
        actAs(student);
        when(access.requireReadAccess(USER, GROUP))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "no"));
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.log(USER, REPORT));
        assertEquals(HttpStatus.FORBIDDEN, statusOf(e));
    }

    @Test
    void chairpersonReadsTheLogWithoutGroupAccess() {
        actAs(chairperson);
        when(decisions.findByReport_IdOrderByDecidedAtAsc(REPORT)).thenReturn(List.of());
        assertEquals(0, service.log(USER, REPORT).size());
        verify(access, never()).requireReadAccess(any(), any());
    }

    // ---- defense list and cut-off ----

    private void windowClosing(String closesAt) {
        SubmissionWindow w = new SubmissionWindow("Fall 2026", Phase.FINAL, Track.THESIS,
                LocalDateTime.parse("2026-11-01T09:00"), LocalDateTime.parse(closesAt), LatePolicy.NO_LATE, null,
                coordinator);
        when(windows.findBySemesterAndPhaseAndTrack("Fall 2026", Phase.FINAL, Track.THESIS))
                .thenReturn(Optional.of(w));
    }

    @Test
    void defenseListIsSavedBeforeTheCutoff() {
        actAsAllocatedSupervisor();
        windowClosing("2026-12-31T23:59:00");   // cut-off 2026-12-17 23:59, now is 2026-12-10
        service.submitDefenseList(USER, List.of(GROUP));
        ArgumentCaptor<DefenseApproval> captor = ArgumentCaptor.forClass(DefenseApproval.class);
        verify(defenseApprovals).save(captor.capture());
        assertEquals(LocalDateTime.parse("2026-12-10T10:00:00"), captor.getValue().getSubmittedAt());
    }

    @Test
    void defenseListIsRefusedAfterTheCutoff() {
        actAsAllocatedSupervisor();
        windowClosing("2026-12-20T23:59:00");   // cut-off 2026-12-06 23:59, now is 2026-12-10
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.submitDefenseList(USER, List.of(GROUP)));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
        assertTrue(e.getReason().contains("cut-off"));
        verify(defenseApprovals, never()).save(any());
    }

    @Test
    void defenseListIsAcceptedExactlyAtTheCutoff() {
        actAsAllocatedSupervisor();
        windowClosing("2026-12-24T10:00:00");   // cut-off is exactly 2026-12-10 10:00 = now
        service.submitDefenseList(USER, List.of(GROUP));
        verify(defenseApprovals).save(any(DefenseApproval.class));
    }

    @Test
    void defenseListNeedsAFinalWindow() {
        actAsAllocatedSupervisor();
        when(windows.findBySemesterAndPhaseAndTrack("Fall 2026", Phase.FINAL, Track.THESIS))
                .thenReturn(Optional.empty());
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.submitDefenseList(USER, List.of(GROUP)));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
    }

    @Test
    void defenseListForAForeignGroupIsForbiddenAndSavesNothing() {
        actAsUnrelatedUser(supervisor);
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.submitDefenseList(USER, List.of(GROUP)));
        assertEquals(HttpStatus.FORBIDDEN, statusOf(e));
        verify(defenseApprovals, never()).save(any());
    }

    @Test
    void defenseListOnlyForSupervisorsAndNeverEmpty() {
        actAs(student);
        assertEquals(HttpStatus.FORBIDDEN, statusOf(assertThrows(ResponseStatusException.class,
                () -> service.submitDefenseList(USER, List.of(GROUP)))));
        actAs(supervisor);
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(assertThrows(ResponseStatusException.class,
                () -> service.submitDefenseList(USER, List.of()))));
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(assertThrows(ResponseStatusException.class,
                () -> service.submitDefenseList(USER, null))));
    }

    @Test
    void groupAlreadyOnTheListIsNotSavedTwice() {
        actAsAllocatedSupervisor();
        windowClosing("2026-12-31T23:59:00");
        when(defenseApprovals.existsByGroup_IdAndSupervisor_Id(GROUP, USER)).thenReturn(true);
        service.submitDefenseList(USER, List.of(GROUP, GROUP));
        verify(defenseApprovals, never()).save(any());
    }

    @Test
    void supervisorSeesOwnListAndCoordinatorSeesAll() {
        DefenseApproval a = new DefenseApproval(group, supervisor, LocalDateTime.parse("2026-12-10T10:00:00"));
        when(defenseApprovals.findBySupervisor_IdOrderBySubmittedAtAsc(USER)).thenReturn(List.of(a));
        when(defenseApprovals.findAllByOrderBySubmittedAtAsc()).thenReturn(List.of(a, a));

        actAs(supervisor);
        List<DefenseApprovalView> own = service.defenseList(USER);
        assertEquals(1, own.size());
        assertEquals("Dr Sup", own.get(0).supervisorName());

        actAs(coordinator);
        assertEquals(2, service.defenseList(USER).size());

        actAs(student);
        assertEquals(HttpStatus.FORBIDDEN, statusOf(assertThrows(ResponseStatusException.class,
                () -> service.defenseList(USER))));
    }
}
