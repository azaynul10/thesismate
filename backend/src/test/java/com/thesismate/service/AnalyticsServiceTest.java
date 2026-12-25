package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.AnalyticsDtos.AnalyticsView;
import com.thesismate.dto.AnalyticsDtos.ApprovalRow;
import com.thesismate.dto.AnalyticsDtos.TrackRow;
import com.thesismate.dto.AnalyticsDtos.WorkloadRow;
import com.thesismate.dto.ProgressSummary;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Milestone;
import com.thesismate.model.Phase;
import com.thesismate.model.ReportStatus;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorCapacity;
import com.thesismate.model.SupervisorProfile;
import com.thesismate.model.Track;
import com.thesismate.repository.AnalyticsRepository;
import com.thesismate.repository.AnalyticsRepository.DecisionCount;
import com.thesismate.repository.AnalyticsRepository.PhaseCount;
import com.thesismate.repository.AnalyticsRepository.RequestCount;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AnalyticsServiceTest {

    private static final String SEMESTER = "Spring 2027";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-02-10T10:00:00Z"), ZoneId.of("UTC"));

    @Mock AnalyticsRepository data;
    @Mock MilestoneService milestones;

    private AnalyticsService service;

    @BeforeEach
    void setUp() {
        service = new AnalyticsService(data, milestones, CLOCK);
    }

    private AppUser person(long id, String name, Role role) {
        AppUser u = new AppUser("u" + id + "@t.test", name, role, "pw", null);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private StudentGroup group(long id, Track track, AppUser leader) {
        StudentGroup g = new StudentGroup(track, SEMESTER, leader);
        ReflectionTestUtils.setField(g, "id", id);
        ReflectionTestUtils.setField(g, "createdAt", LocalDateTime.of(2027, 1, 5, 9, 0));
        return g;
    }

    private Allocation allocation(StudentGroup g, AppUser supervisor, Allocation.Status status) {
        Allocation a = mock(Allocation.class);
        when(a.getGroup()).thenReturn(g);
        when(a.getSupervisor()).thenReturn(supervisor);
        when(a.getStatus()).thenReturn(status);
        return a;
    }

    private SupervisorCapacity capacity(AppUser supervisor, int slots) {
        return new SupervisorCapacity(new SupervisorProfile(supervisor, null, null), SEMESTER, slots);
    }

    /** Group 1 thesis, supervised; 2 thesis, finished; 3 project, unmatched with an open request. */
    private void aNormalSemester() {
        AppUser alice = person(1, "Alice", Role.STUDENT);
        AppUser bob = person(2, "Bob", Role.STUDENT);
        AppUser cara = person(3, "Cara", Role.STUDENT);
        AppUser busy = person(20, "Dr. Busy", Role.SUPERVISOR);
        AppUser free = person(21, "Dr. Free", Role.SUPERVISOR);
        AppUser zero = person(22, "Dr. Zero", Role.SUPERVISOR);
        AppUser gone = person(23, "Dr. Gone", Role.SUPERVISOR);
        StudentGroup g1 = group(1, Track.THESIS, alice);
        StudentGroup g2 = group(2, Track.THESIS, bob);
        StudentGroup g3 = group(3, Track.PROJECT, cara);
        when(data.activeGroups(SEMESTER)).thenReturn(List.of(g1, g2, g3));
        when(data.activeMembers(SEMESTER)).thenReturn(List.of(new GroupMember(g1, alice), new GroupMember(g2, bob),
                new GroupMember(g3, cara)));
        List<Allocation> allocations = List.of(allocation(g1, busy, Allocation.Status.ACTIVE),
                allocation(g2, busy, Allocation.Status.COMPLETED), allocation(g3, gone, Allocation.Status.ENDED));
        when(data.allocations(SEMESTER)).thenReturn(allocations);
        when(data.capacities(SEMESTER)).thenReturn(List.of(capacity(free, 3), capacity(busy, 1), capacity(zero, 0)));
        when(data.requestCounts(SEMESTER)).thenReturn(List.of(
                new RequestCount(SupervisionRequest.Status.ACCEPTED, 2L),
                new RequestCount(SupervisionRequest.Status.REJECTED, 1L),
                new RequestCount(SupervisionRequest.Status.EXPIRED, 7L)));
        SupervisionRequest open = mock(SupervisionRequest.class);
        when(open.getGroup()).thenReturn(g3);
        when(data.openRequests(any(), any())).thenReturn(List.of(open));
        when(data.decisionCounts(SEMESTER)).thenReturn(List.of(
                new DecisionCount(ReportStatus.SUBMITTED, ReportStatus.SUPERVISOR_APPROVED, 3L),
                new DecisionCount(ReportStatus.SUBMITTED, ReportStatus.REVISION_REQUIRED, 1L),
                new DecisionCount(ReportStatus.SUBMITTED, ReportStatus.REJECTED, 1L)));
        when(data.reportsWithStatus(SEMESTER, ReportStatus.SUPERVISOR_APPROVED)).thenReturn(3L);
        when(data.passedPhases(SEMESTER)).thenReturn(List.of(new PhaseCount(Track.THESIS, Phase.PRE_THESIS_1, 2L)));
        when(milestones.progressOf(List.of(1L, 2L, 3L))).thenReturn(Map.of(
                1L, new ProgressSummary(50, 4, 2, 1, 2, 0, 1), 2L, new ProgressSummary(100, 3, 3, 0, 1, 1, 0),
                3L, new ProgressSummary(0, 0, 0, 0, 0, 0, 0)));
        when(data.overdueMilestones(SEMESTER, LocalDate.of(2027, 2, 10))).thenReturn(List.of(new Milestone(g1,
                "Literature review", null, Phase.PRE_THESIS_1, LocalDate.of(2027, 2, 1), 1, false, null, alice)));
    }

    @Test
    void groupsWithoutLiveOrFinishedSupervisionAreUnmatched() {
        aNormalSemester();
        AnalyticsView view = service.analytics(" " + SEMESTER + " ");
        assertEquals(3, view.totals().activeGroups());
        assertEquals(3, view.totals().students());
        assertEquals(1, view.totals().unmatchedGroups());
        assertEquals(3L, view.unmatched().get(0).groupId());
        assertEquals(List.of("Cara"), view.unmatched().get(0).memberNames());
        assertEquals(1, view.unmatched().get(0).openRequests());
        assertEquals(50, view.totals().averageCompletion());
    }

    @Test
    void workloadListsTheFullestSupervisorFirstAndIgnoresEndedAllocations() {
        aNormalSemester();
        List<WorkloadRow> rows = service.analytics(SEMESTER).workload();
        assertEquals(List.of("Dr. Busy", "Dr. Free", "Dr. Zero"), rows.stream().map(WorkloadRow::supervisorName).toList());
        assertEquals(new WorkloadRow(20L, "Dr. Busy", 1, 1, 1, 100), rows.get(0));
        assertEquals(0, rows.get(1).usedPercent());
        assertNull(rows.get(2).usedPercent());
    }

    @Test
    void ratesCountDecisionsOnly() {
        aNormalSemester();
        List<ApprovalRow> rows = service.analytics(SEMESTER).approvals();
        assertEquals(new ApprovalRow("Supervision requests", 2, 1, 1, 67), rows.get(0));
        assertEquals(new ApprovalRow("Reports: supervisor decision", 3, 2, 0, 60), rows.get(1));
        assertEquals(new ApprovalRow("Reports: committee decision", 0, 0, 3, null), rows.get(2));
    }

    @Test
    void everyTrackHasARowWithItsOwnProgress() {
        aNormalSemester();
        List<TrackRow> rows = service.analytics(SEMESTER).tracks();
        assertEquals(List.of(Track.values()), rows.stream().map(TrackRow::track).toList());
        TrackRow thesis = rows.stream().filter(r -> r.track() == Track.THESIS).findFirst().orElseThrow();
        assertEquals(new TrackRow(Track.THESIS, 2, 2, 75, 1, 1, 2, 0, 0), thesis);
        TrackRow internship = rows.stream().filter(r -> r.track() == Track.INTERNSHIP).findFirst().orElseThrow();
        assertEquals(0, internship.groups());
        assertNull(internship.averageCompletion());
    }

    @Test
    void overdueMilestonesShowHowLateTheyAre() {
        aNormalSemester();
        AnalyticsView view = service.analytics(SEMESTER);
        assertEquals(9, view.overdue().get(0).daysOverdue());
        assertEquals(1, view.totals().overdueMilestones());
    }

    @Test
    void aSemesterIsRequired() {
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> service.analytics(" ")).getStatusCode().value());
    }

    @Test
    void semestersAreSortedByTimeNotByName() {
        when(data.groupSemesters()).thenReturn(List.of("Fall 2026", "Spring 2027", "Summer 2026"));
        when(data.capacitySemesters()).thenReturn(List.of("Spring 2027", "Spring 2026", "odd"));
        assertEquals(List.of("Spring 2027", "Fall 2026", "Summer 2026", "Spring 2026", "odd"), service.semesters());
    }

    // ---- PDF ----

    private static String textOf(byte[] pdf) throws Exception {
        PdfReader reader = new PdfReader(pdf);
        StringBuilder text = new StringBuilder();
        for (int page = 1; page <= reader.getNumberOfPages(); page++) {
            text.append(new PdfTextExtractor(reader).getTextFromPage(page)).append('\n');
        }
        reader.close();
        return text.toString();
    }

    @Test
    void thePdfContainsTheSameNumbers() throws Exception {
        aNormalSemester();
        String text = textOf(new AnalyticsPdfWriter().write(service.analytics(SEMESTER)));
        for (String expected : List.of("Spring 2027", "Dr. Busy", "Cara", "67%", "Literature review", "1 Feb 2027", "75%")) {
            assertTrue(text.contains(expected), expected + " is missing in: " + text);
        }
    }

    @Test
    void anEmptySemesterStillGivesAReport() throws Exception {
        when(milestones.progressOf(List.of())).thenReturn(Map.of());
        AnalyticsView view = service.analytics("Fall 2030");
        assertNull(view.totals().averageCompletion());
        String text = textOf(new AnalyticsPdfWriter().write(view));
        assertTrue(text.contains("Every active group has a supervisor."));
        assertTrue(text.contains("n/a"));
    }

    @Test
    void aLongTableRepeatsItsTitleOnEveryPage() throws Exception {
        aNormalSemester();
        AnalyticsView v = service.analytics(SEMESTER);
        AnalyticsView late = new AnalyticsView(v.semester(), v.generatedAt(), v.totals(), v.workload(), v.unmatched(),
                v.approvals(), v.tracks(), Collections.nCopies(120, v.overdue().get(0)));
        PdfReader reader = new PdfReader(new AnalyticsPdfWriter().write(late));
        assertTrue(reader.getNumberOfPages() >= 3);
        for (int page = 2; page <= reader.getNumberOfPages(); page++) {
            String text = new PdfTextExtractor(reader).getTextFromPage(page);
            assertTrue(text.contains("Overdue milestones") && text.contains("Days late"), "page " + page + ": " + text);
        }
        reader.close();
    }
}
