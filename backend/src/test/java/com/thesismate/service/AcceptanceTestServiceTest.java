package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.AcceptanceDtos.AcceptanceView;
import com.thesismate.dto.AcceptanceDtos.DemoRequest;
import com.thesismate.dto.AcceptanceDtos.DemoView;
import com.thesismate.dto.AcceptanceDtos.MarkRequest;
import com.thesismate.dto.AcceptanceDtos.RequirementRequest;
import com.thesismate.dto.AcceptanceDtos.TestCaseRequest;
import com.thesismate.model.AcceptanceTestCase;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.DemoResult;
import com.thesismate.model.DemoStatus;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Phase;
import com.thesismate.model.ProjectDemo;
import com.thesismate.model.ProjectRelease;
import com.thesismate.model.ProjectRequirement;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.TaskSource;
import com.thesismate.model.Track;
import com.thesismate.repository.AcceptanceTestCaseRepository;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.DemoResultRepository;
import com.thesismate.repository.EvaluationPanelRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.ProjectDemoRepository;
import com.thesismate.repository.ProjectReleaseRepository;
import com.thesismate.repository.ProjectRequirementRepository;
import com.thesismate.repository.StudentGroupRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AcceptanceTestServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneId.of("UTC"));
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);
    private static final TestCaseRequest CASE = new TestCaseRequest("Login works", "Sign in", "Home page opens");

    @Mock ProjectRequirementRepository requirements;
    @Mock AcceptanceTestCaseRepository testCases;
    @Mock ProjectDemoRepository demos;
    @Mock DemoResultRepository results;
    @Mock ProjectReleaseRepository releases;
    @Mock EvaluationPanelRepository panels;
    @Mock AllocationRepository allocations;
    @Mock GroupMemberRepository members;
    @Mock StudentGroupRepository groups;
    @Mock AppUserRepository users;
    @Mock MilestoneService milestones;
    @Mock ApplicationEventPublisher events;

    private final List<AcceptanceTestCase> cases = new ArrayList<>();
    private final List<DemoResult> marks = new ArrayList<>();
    private AcceptanceTestService service;
    private StudentGroup group;
    private AppUser student;
    private ProjectRequirement requirement;
    private ProjectRelease release;

    @BeforeEach
    void setUp() {
        GroupAccessService access = new GroupAccessService(users, groups, members, allocations);
        service = new AcceptanceTestService(requirements, testCases, demos, results, releases, panels, allocations,
                members, groups, access, milestones, events, CLOCK);
        student = person(1L, Role.STUDENT);
        person(3L, Role.STUDENT);
        person(20L, Role.SUPERVISOR);
        person(21L, Role.SUPERVISOR);
        person(30L, Role.EVALUATOR);
        useTrack(Track.PROJECT);
        when(allocations.existsByGroupIdAndSupervisorIdAndStatus(10L, 20L, Allocation.Status.ACTIVE)).thenReturn(true);
        when(panels.isOnPanel(30L, 10L, Phase.PRE_THESIS_1)).thenReturn(true);

        requirement = new ProjectRequirement(group, 1, "Users can sign in", student, NOW);
        ReflectionTestUtils.setField(requirement, "id", 50L);
        when(requirements.findById(50L)).thenReturn(Optional.of(requirement));
        when(testCases.findByRequirement_Group_IdOrderByRequirement_NumberAscIdAsc(10L)).thenReturn(cases);
        when(testCases.existsByRequirement_Group_Id(10L)).thenAnswer(i -> !cases.isEmpty());
        release = new ProjectRelease(group, null, Phase.PRE_THESIS_1, "v0.1", "abc", "First", "Notes", "https://v.test", student);
        when(releases.findByGroup_Id(10L)).thenReturn(List.of(release));
        when(results.findByDemo_Id(any())).thenReturn(marks);
        when(results.saveAndFlush(any())).thenAnswer(i -> {
            DemoResult r = i.getArgument(0);
            if (!marks.contains(r)) {
                marks.add(r);
            }
            return r;
        });
        when(results.findByDemo_IdAndTestCase_Id(anyLong(), anyLong())).thenAnswer(i -> marks.stream()
                .filter(r -> r.getTestCase().getId().equals(i.getArgument(1))).findFirst());
        when(results.existsByDemo_Id(any())).thenAnswer(i -> !marks.isEmpty());
        when(demos.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(requirements.save(any())).thenAnswer(i -> i.getArgument(0));
        when(testCases.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private AppUser person(long id, Role role) {
        AppUser u = new AppUser("u" + id + "@t.test", "User " + id, role, "pw", null);
        ReflectionTestUtils.setField(u, "id", id);
        when(users.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    private void useTrack(Track track) {
        group = new StudentGroup(track, "Spring 2027", student);
        ReflectionTestUtils.setField(group, "id", 10L);
        when(groups.findById(10L)).thenReturn(Optional.of(group));
        when(groups.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(members.findByGroupIdAndActiveTrue(10L)).thenReturn(List.of(new GroupMember(group, student)));
    }

    private AcceptanceTestCase testCase(long id, String title) {
        AcceptanceTestCase c = new AcceptanceTestCase(requirement, title, "Steps", "Expected", student, NOW);
        ReflectionTestUtils.setField(c, "id", id);
        when(testCases.findById(id)).thenReturn(Optional.of(c));
        cases.add(c);
        return c;
    }

    private ProjectDemo demo(LocalDateTime at) {
        ProjectDemo d = new ProjectDemo(release, at, "UB80601", student, NOW);
        ReflectionTestUtils.setField(d, "id", 7L);
        when(demos.findByIdForUpdate(7L)).thenReturn(Optional.of(d));
        when(demos.findFirstByGroup_IdAndStatus(10L, DemoStatus.SCHEDULED)).thenReturn(Optional.of(d));
        when(demos.findByGroup_IdOrderByScheduledAtDescIdDesc(10L)).thenReturn(List.of(d));
        return d;
    }

    private void assertStatus(int expected, Executable call) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, call).getStatusCode().value());
    }

    // ---- requirements and cases ----

    @Test
    void requirementsAreNumberedInsideTheGroup() {
        when(requirements.lastNumber(10L)).thenReturn(4);
        assertEquals(5, service.addRequirement(1L, 10L, new RequirementRequest(" Reports ")).number());
    }

    @Test
    void onlyMembersOfActiveProjectGroupsEdit() {
        assertStatus(403, () -> service.addRequirement(3L, 10L, new RequirementRequest("X")));
        assertStatus(403, () -> service.addTestCase(20L, 50L, CASE));
        group.disband();
        assertStatus(409, () -> service.addTestCase(1L, 50L, CASE));
        useTrack(Track.THESIS);
        assertStatus(400, () -> service.addRequirement(1L, 10L, new RequirementRequest("X")));
    }

    @Test
    void casesAreFrozenWhileADemoRuns() {
        testCase(60L, "Login");
        demo(NOW.plusMinutes(1));
        service.updateTestCase(1L, 60L, CASE);
        demo(NOW);
        assertStatus(409, () -> service.updateTestCase(1L, 60L, CASE));
        assertStatus(409, () -> service.addRequirement(1L, 10L, new RequirementRequest("Late")));
        AcceptanceView view = service.overview(1L, 10L);
        assertFalse(view.canEdit());
    }

    @Test
    void aTestedCaseStaysAsItIs() {
        testCase(60L, "Login");
        when(results.existsByTestCase_Id(60L)).thenReturn(true);
        when(results.existsByTestCase_Requirement_Id(50L)).thenReturn(true);
        when(testCases.existsByRequirement_Id(50L)).thenReturn(true);
        assertStatus(409, () -> service.updateTestCase(1L, 60L, CASE));
        assertStatus(409, () -> service.deleteTestCase(1L, 60L));
        assertStatus(409, () -> service.renameRequirement(1L, 50L, new RequirementRequest("New")));
        assertStatus(409, () -> service.deleteRequirement(1L, 50L));
    }

    @Test
    void aScheduledDemoKeepsAtLeastOneCase() {
        AcceptanceTestCase only = testCase(60L, "Login");
        demo(NOW.plusDays(1));
        assertStatus(409, () -> service.deleteTestCase(1L, 60L));
        testCase(61L, "Logout");
        service.deleteTestCase(1L, 60L);
        verify(testCases).delete(only);
    }

    // ---- scheduling ----

    @Test
    void aDemoNeedsTheReleaseOfItsPhaseACaseAndAFutureTime() {
        assertStatus(409, () -> service.schedule(1L, 10L, new DemoRequest(Phase.PRE_THESIS_1, NOW.plusDays(1), "Lab")));
        testCase(60L, "Login");
        assertStatus(409, () -> service.schedule(1L, 10L, new DemoRequest(Phase.PRE_THESIS_2, NOW.plusDays(1), "Lab")));
        assertStatus(400, () -> service.schedule(1L, 10L, new DemoRequest(Phase.PRE_THESIS_1, NOW, "Lab")));
        verify(demos, never()).saveAndFlush(any());
        DemoView view = service.schedule(1L, 10L, new DemoRequest(Phase.PRE_THESIS_1, NOW.plusDays(1), " Lab "));
        assertEquals("v0.1", view.releaseTag());
        assertEquals("Lab", view.location());
        assertNull(view.passRate());
    }

    @Test
    void onlyOneDemoIsScheduledAtATime() {
        testCase(60L, "Login");
        demo(NOW.plusDays(1));
        assertStatus(409, () -> service.schedule(1L, 10L, new DemoRequest(Phase.PRE_THESIS_1, NOW.plusDays(2), "Lab")));
    }

    @Test
    void aDemoCanBeCancelledUntilMarkingBegins() {
        testCase(60L, "Login");
        ProjectDemo d = demo(NOW);
        assertStatus(403, () -> service.cancel(30L, 7L));
        service.mark(20L, 7L, 60L, new MarkRequest(true, null));
        assertStatus(409, () -> service.cancel(1L, 7L));
        marks.clear();
        assertEquals(DemoStatus.CANCELLED, service.cancel(1L, 7L).status());
        assertEquals(DemoStatus.CANCELLED, d.getStatus());
        assertStatus(409, () -> service.cancel(1L, 7L));
    }

    // ---- marking ----

    @Test
    void supervisorsAndThePanelMarkFromTheStartOfTheDemo() {
        testCase(60L, "Login");
        demo(NOW.plusMinutes(1));
        assertStatus(409, () -> service.mark(20L, 7L, 60L, new MarkRequest(true, null)));
        demo(NOW);
        assertTrue(service.mark(20L, 7L, 60L, new MarkRequest(true, null)).cases().get(0).passed());
        assertFalse(service.mark(30L, 7L, 60L, new MarkRequest(false, "Crashes")).cases().get(0).passed());
        assertEquals(1, marks.size());
        assertStatus(403, () -> service.mark(1L, 7L, 60L, new MarkRequest(true, null)));
        assertStatus(403, () -> service.mark(21L, 7L, 60L, new MarkRequest(true, null)));
    }

    @Test
    void aFailedCaseNeedsANote() {
        testCase(60L, "Login");
        demo(NOW);
        assertStatus(400, () -> service.mark(20L, 7L, 60L, new MarkRequest(false, "  ")));
        assertTrue(marks.isEmpty());
    }

    @Test
    void anotherGroupsCaseCannotBeMarked() {
        demo(NOW);
        StudentGroup other = new StudentGroup(Track.PROJECT, "Spring 2027", student);
        ReflectionTestUtils.setField(other, "id", 11L);
        AcceptanceTestCase foreign = new AcceptanceTestCase(new ProjectRequirement(other, 1, "X", student, NOW),
                "T", "S", "E", student, NOW);
        when(testCases.findById(99L)).thenReturn(Optional.of(foreign));
        assertStatus(400, () -> service.mark(20L, 7L, 99L, new MarkRequest(true, null)));
    }

    // ---- completing ----

    @Test
    void completingCalculatesThePassRateAndTurnsFailuresIntoTasks() {
        testCase(60L, "Login");
        testCase(61L, "Logout");
        testCase(62L, "Export");
        demo(NOW);
        service.mark(20L, 7L, 60L, new MarkRequest(true, null));
        service.mark(20L, 7L, 61L, new MarkRequest(true, "Fine"));
        assertStatus(409, () -> service.complete(20L, 7L));
        verifyNoInteractions(milestones);
        service.mark(20L, 7L, 62L, new MarkRequest(false, "File is empty"));

        DemoView view = service.complete(20L, 7L);
        assertEquals(DemoStatus.COMPLETED, view.status());
        assertEquals(67, view.passRate());
        verify(milestones).addGeneratedTask(eq(10L), isNull(), eq("Fix failed test: Export"), contains("File is empty"),
                isNull(), isNull(), eq(TaskSource.ACCEPTANCE_TEST), eq("demo-7-case-62"), eq(20L));
        verifyNoMoreInteractions(milestones);
        assertStatus(409, () -> service.complete(20L, 7L));
        assertStatus(409, () -> service.mark(20L, 7L, 60L, new MarkRequest(false, "Too late")));
    }

    @Test
    void aFinishedDemoDoesNotShowCasesWrittenLater() {
        testCase(60L, "Login");
        demo(NOW);
        service.mark(20L, 7L, 60L, new MarkRequest(true, null));
        service.complete(20L, 7L);
        testCase(61L, "New idea");
        DemoView view = service.overview(1L, 10L).demos().get(0);
        assertEquals(1, view.totalCases());
        assertEquals(100, view.passRate());
    }

    @Test
    void otherTracksGetAnExplanation() {
        useTrack(Track.THESIS);
        AcceptanceView view = service.overview(1L, 10L);
        assertFalse(view.applicable());
        assertStatus(403, () -> service.overview(3L, 10L));
    }
}
