package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.ReviewMessageRequest;
import com.thesismate.dto.ReviewThreadRequest;
import com.thesismate.dto.ReviewThreadView;
import com.thesismate.model.AppUser;
import com.thesismate.model.Report;
import com.thesismate.model.ReportStatus;
import com.thesismate.model.ReportVersion;
import com.thesismate.model.Role;
import com.thesismate.model.ReviewMessage;
import com.thesismate.model.ReviewThread;
import com.thesismate.model.ReviewThreadStatus;
import com.thesismate.model.StudentGroup;
import com.thesismate.repository.ReportVersionRepository;
import com.thesismate.repository.ReviewMessageRepository;
import com.thesismate.repository.ReviewThreadRepository;
import com.thesismate.service.GroupAccessService.Access;
import com.thesismate.service.GroupAccessService.Viewer;

/** F12: rules of the review service, with the repositories and the access service replaced by mocks. */
class ReviewServiceTest {

    private static final Long USER = 5L;
    private static final Long GROUP = 3L;
    private static final Long VERSION = 9L;
    private static final Long THREAD = 21L;

    private ReportVersionRepository versions;
    private ReviewThreadRepository threads;
    private ReviewMessageRepository messages;
    private GroupAccessService access;
    private ReviewService service;

    private StudentGroup group;
    private Report report;
    private ReportVersion version;
    private AppUser supervisor;
    private AppUser student;

    @BeforeEach
    void setUp() {
        versions = mock(ReportVersionRepository.class);
        threads = mock(ReviewThreadRepository.class);
        messages = mock(ReviewMessageRepository.class);
        access = mock(GroupAccessService.class);
        service = new ReviewService(versions, threads, messages, access);

        group = mock(StudentGroup.class);
        when(group.getId()).thenReturn(GROUP);
        report = mock(Report.class);
        when(report.getGroup()).thenReturn(group);
        version = mock(ReportVersion.class);
        when(version.getReport()).thenReturn(report);
        when(versions.findById(VERSION)).thenReturn(Optional.of(version));
        supervisor = new AppUser("sup@x.com", "Dr Sup", Role.SUPERVISOR, "pw", null);
        student = new AppUser("stu@x.com", "Stu Dent", Role.STUDENT, "pw", "20101001");
        when(threads.save(any(ReviewThread.class))).thenAnswer(i -> i.getArgument(0));
        when(messages.findByThread_IdOrderByCreatedAtAscIdAsc(any())).thenReturn(List.of());
    }

    private void asSupervisor() {
        when(access.requireAllocatedSupervisor(USER, GROUP)).thenReturn(new Access(supervisor, group, Viewer.SUPERVISOR));
    }

    private ReviewThread thread(ReviewThreadStatus status) {
        ReviewThread t = new ReviewThread(version, "Introduction", 2, supervisor);
        if (status != ReviewThreadStatus.OPEN) {
            t.close(status, supervisor);
        }
        when(threads.findById(THREAD)).thenReturn(Optional.of(t));
        return t;
    }

    private static HttpStatus statusOf(ResponseStatusException e) {
        return HttpStatus.valueOf(e.getStatusCode().value());
    }

    // ---- open ----

    @Test
    void openCreatesThreadAndFirstMessage() {
        asSupervisor();
        ReviewThreadView view = service.open(USER, VERSION, new ReviewThreadRequest("  Methodology ", 4, " Explain the sampling "));
        assertEquals("Methodology", view.sectionLabel());
        assertEquals(4, view.pageNumber());
        assertEquals(ReviewThreadStatus.OPEN, view.status());
        verify(messages).save(any(ReviewMessage.class));
    }

    @Test
    void openByNonSupervisorIsForbidden() {
        when(access.requireAllocatedSupervisor(USER, GROUP))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "no"));
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.open(USER, VERSION, new ReviewThreadRequest("A", null, "b")));
        assertEquals(HttpStatus.FORBIDDEN, statusOf(e));
        verify(threads, never()).save(any());
    }

    @Test
    void openOnLockedReportIsConflict() {
        asSupervisor();
        when(report.isLocked()).thenReturn(true);
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.open(USER, VERSION, new ReviewThreadRequest("A", null, "b")));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
    }

    @Test
    void openOnInactiveGroupIsConflict() {
        asSupervisor();
        org.mockito.Mockito.doThrow(new ResponseStatusException(HttpStatus.CONFLICT, "inactive"))
                .when(access).requireActive(group);
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.open(USER, VERSION, new ReviewThreadRequest("A", null, "b")));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
    }

    @Test
    void openRejectsBlankSectionAndBlankComment() {
        asSupervisor();
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(assertThrows(ResponseStatusException.class,
                () -> service.open(USER, VERSION, new ReviewThreadRequest("   ", null, "b")))));
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(assertThrows(ResponseStatusException.class,
                () -> service.open(USER, VERSION, new ReviewThreadRequest("A", null, "   ")))));
    }

    @Test
    void openUnknownVersionIsNotFound() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.open(USER, 999L, new ReviewThreadRequest("A", null, "b")));
        assertEquals(HttpStatus.NOT_FOUND, statusOf(e));
    }

    // ---- reply ----

    @Test
    void memberCanReplyToOpenThread() {
        thread(ReviewThreadStatus.OPEN);
        when(access.requireReadAccess(USER, GROUP)).thenReturn(new Access(student, group, Viewer.MEMBER));
        service.reply(USER, THREAD, new ReviewMessageRequest(" Fixed it "));
        verify(messages).save(any(ReviewMessage.class));
    }

    @Test
    void coordinatorCannotReply() {
        thread(ReviewThreadStatus.OPEN);
        AppUser coordinator = new AppUser("c@x.com", "Coord", Role.COORDINATOR, "pw", null);
        when(access.requireReadAccess(USER, GROUP)).thenReturn(new Access(coordinator, group, Viewer.COORDINATOR));
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.reply(USER, THREAD, new ReviewMessageRequest("hi")));
        assertEquals(HttpStatus.FORBIDDEN, statusOf(e));
        verify(messages, never()).save(any());
    }

    @Test
    void cannotReplyToResolvedThread() {
        thread(ReviewThreadStatus.RESOLVED);
        when(access.requireReadAccess(USER, GROUP)).thenReturn(new Access(student, group, Viewer.MEMBER));
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.reply(USER, THREAD, new ReviewMessageRequest("hi")));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
    }

    @Test
    void replyRejectsBlankComment() {
        thread(ReviewThreadStatus.OPEN);
        when(access.requireReadAccess(USER, GROUP)).thenReturn(new Access(student, group, Viewer.MEMBER));
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.reply(USER, THREAD, new ReviewMessageRequest("  ")));
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(e));
    }

    // ---- resolve ----

    @Test
    void supervisorResolvesOpenThread() {
        thread(ReviewThreadStatus.OPEN);
        asSupervisor();
        ReviewThreadView view = service.resolve(USER, THREAD);
        assertEquals(ReviewThreadStatus.RESOLVED, view.status());
        assertEquals("Dr Sup", view.closedByName());
    }

    @Test
    void cannotResolveClosedThread() {
        thread(ReviewThreadStatus.RESOLVED);
        asSupervisor();
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.resolve(USER, THREAD));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
    }

    // ---- request revision ----

    @Test
    void requestRevisionClosesThreadAndSetsReportStatus() {
        thread(ReviewThreadStatus.OPEN);
        asSupervisor();
        ReviewThreadView view = service.requestRevision(USER, THREAD);
        assertEquals(ReviewThreadStatus.REVISION_REQUESTED, view.status());
        verify(report).changeStatus(ReportStatus.REVISION_REQUIRED);
    }

    @Test
    void requestRevisionOnLockedReportIsConflict() {
        thread(ReviewThreadStatus.OPEN);
        asSupervisor();
        when(report.isLocked()).thenReturn(true);
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.requestRevision(USER, THREAD));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
        verify(report, never()).changeStatus(any());
    }

    @Test
    void requestRevisionOnClosedThreadIsConflict() {
        thread(ReviewThreadStatus.REVISION_REQUESTED);
        asSupervisor();
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.requestRevision(USER, THREAD));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
    }

    // ---- list ----

    @Test
    void listChecksReadAccess() {
        when(access.requireReadAccess(USER, GROUP)).thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "no"));
        ResponseStatusException e = assertThrows(ResponseStatusException.class, () -> service.list(USER, VERSION));
        assertEquals(HttpStatus.FORBIDDEN, statusOf(e));
    }

    @Test
    void listReturnsThreadsOfVersion() {
        when(access.requireReadAccess(USER, GROUP)).thenReturn(new Access(student, group, Viewer.MEMBER));
        ReviewThread t = new ReviewThread(version, "Abstract", null, supervisor);
        when(threads.findByReportVersion_IdOrderByCreatedAtAsc(VERSION)).thenReturn(List.of(t));
        List<ReviewThreadView> result = service.list(USER, VERSION);
        assertEquals(1, result.size());
        assertEquals("Abstract", result.get(0).sectionLabel());
    }
}
