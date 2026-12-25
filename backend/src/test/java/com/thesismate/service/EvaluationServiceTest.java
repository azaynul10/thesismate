package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.EvaluationDtos.AssignmentView;
import com.thesismate.dto.EvaluationDtos.CreatePanelRequest;
import com.thesismate.dto.EvaluationDtos.PanelView;
import com.thesismate.dto.EvaluationDtos.SubmitScoresRequest;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.EvaluationOutcome;
import com.thesismate.model.EvaluationPanel;
import com.thesismate.model.GroupMember;
import com.thesismate.model.PanelEvaluator;
import com.thesismate.model.Phase;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.EvaluationPanelRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.service.EvaluationRubrics.Criterion;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EvaluationServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneId.of("UTC"));
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 10, 0);

    @Mock EvaluationPanelRepository panels;
    @Mock StudentGroupRepository groups;
    @Mock GroupMemberRepository members;
    @Mock AllocationRepository allocations;
    @Mock AppUserRepository users;
    @Mock DefenseEligibility defenseEligibility;
    @Mock SupervisionCompletionService completion;
    @Mock ApplicationEventPublisher events;
    @Mock Allocation allocation;

    private final List<EvaluationPanel> stored = new ArrayList<>();
    private EvaluationService service;
    private StudentGroup group;
    private AppUser student;
    private AppUser supervisor;
    private AppUser coordinator;

    @BeforeEach
    void setUp() {
        GroupAccessService access = new GroupAccessService(users, groups, members, allocations);
        service = new EvaluationService(panels, groups, members, allocations, access, defenseEligibility,
                completion, events, CLOCK);
        student = person(1L, Role.STUDENT);
        supervisor = person(20L, Role.SUPERVISOR);
        coordinator = person(40L, Role.COORDINATOR);
        person(21L, Role.SUPERVISOR);
        person(30L, Role.EVALUATOR);
        person(31L, Role.CHAIRPERSON);
        useTrack(Track.THESIS);
        when(allocation.getSupervisor()).thenReturn(supervisor);
        when(allocations.findByGroupIdAndStatus(10L, Allocation.Status.ACTIVE)).thenReturn(List.of(allocation));
        when(panels.findByGroup_IdInOrderByCreatedAtDescIdDesc(any())).thenReturn(stored);
        when(panels.findAllByOrderByCreatedAtDescIdDesc()).thenReturn(stored);
        when(panels.saveAndFlush(any(EvaluationPanel.class))).thenAnswer(i -> i.getArgument(0));
    }

    private void useTrack(Track track) {
        group = new StudentGroup(track, "Spring 2027", student);
        ReflectionTestUtils.setField(group, "id", 10L);
        when(groups.findById(10L)).thenReturn(Optional.of(group));
        when(groups.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(members.findByGroupIdAndActiveTrue(10L)).thenReturn(List.of(new GroupMember(group, student)));
    }

    private AppUser person(long id, Role role) {
        AppUser u = new AppUser("u" + id + "@t.test", "User " + id, role, "pw", null);
        ReflectionTestUtils.setField(u, "id", id);
        when(users.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    private EvaluationPanel panel(Phase phase, int attempt, long... evaluators) {
        EvaluationPanel p = new EvaluationPanel(group, phase, attempt, coordinator, NOW);
        ReflectionTestUtils.setField(p, "id", 100L + stored.size());
        for (long id : evaluators) {
            p.getEvaluators().add(new PanelEvaluator(p, users.findById(id).orElseThrow()));
        }
        stored.add(p);
        when(panels.findByIdForUpdate(p.getId())).thenReturn(Optional.of(p));
        return p;
    }

    private void released(Phase phase, int attempt, EvaluationOutcome outcome) {
        panel(phase, attempt, 30L, 31L).release(outcome, BigDecimal.valueOf(70), NOW);
    }

    /** A full sheet of the group's rubric whose points add up to the total. */
    private Map<String, Integer> points(int total) {
        Map<String, Integer> result = new HashMap<>();
        int left = total;
        for (Criterion c : EvaluationRubrics.forTrack(group.getTrack())) {
            int give = Math.min(left, c.maxPoints());
            result.put(c.key(), give);
            left -= give;
        }
        assertEquals(0, left);
        return result;
    }

    private SubmitScoresRequest sheet(int total, boolean convinced) {
        return new SubmitScoresRequest(points(total), convinced, convinced ? null : "Not enough results");
    }

    private void assertStatus(int expected, Executable call) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, call).getStatusCode().value());
    }

    private CreatePanelRequest request(Phase phase, Long... evaluators) {
        return new CreatePanelRequest(10L, phase, List.of(evaluators));
    }

    // ---- rubrics ----

    @ParameterizedTest
    @EnumSource(Track.class)
    void everyRubricAddsUpToOneHundredWithUniqueKeys(Track track) {
        List<Criterion> rubric = EvaluationRubrics.forTrack(track);
        assertEquals(100, rubric.stream().mapToInt(Criterion::maxPoints).sum());
        assertEquals(rubric.size(), rubric.stream().map(Criterion::key).distinct().count());
    }

    // ---- opening a panel ----

    @Test
    void theCoordinatorOpensThePanelOfTheFirstPhase() {
        PanelView view = service.createPanel(40L, request(Phase.PRE_THESIS_1, 30L, 21L));
        assertEquals(1, view.attempt());
        assertEquals(2, view.evaluators().size());
        assertNull(view.result());
    }

    @Test
    void phasesCannotBeSkipped() {
        assertStatus(409, () -> service.createPanel(40L, request(Phase.PRE_THESIS_2, 30L, 31L)));
        released(Phase.PRE_THESIS_1, 1, EvaluationOutcome.PROMOTED);
        assertStatus(409, () -> service.createPanel(40L, request(Phase.PRE_THESIS_1, 30L, 31L)));
        assertEquals(Phase.PRE_THESIS_2, service.createPanel(40L, request(Phase.PRE_THESIS_2, 30L, 31L)).phase());
    }

    @Test
    void aPhaseThatWasNotPassedIsEvaluatedAgain() {
        released(Phase.PRE_THESIS_1, 1, EvaluationOutcome.NOT_PROMOTED);
        released(Phase.PRE_THESIS_1, 2, EvaluationOutcome.INCOMPLETE);
        assertStatus(409, () -> service.createPanel(40L, request(Phase.PRE_THESIS_2, 30L, 31L)));
        assertEquals(3, service.createPanel(40L, request(Phase.PRE_THESIS_1, 30L, 31L)).attempt());
    }

    @Test
    void onlyOnePanelScoresAtATime() {
        panel(Phase.PRE_THESIS_1, 1, 30L, 31L);
        assertStatus(409, () -> service.createPanel(40L, request(Phase.PRE_THESIS_1, 30L, 31L)));
    }

    @Test
    void theFinalNeedsTheDefenseListAndTheTrackRequirements() {
        released(Phase.PRE_THESIS_1, 1, EvaluationOutcome.PROMOTED);
        released(Phase.PRE_THESIS_2, 1, EvaluationOutcome.PROMOTED);
        assertStatus(409, () -> service.createPanel(40L, request(Phase.FINAL, 30L, 31L)));

        when(panels.onDefenseList(10L)).thenReturn(true);
        doThrow(new ResponseStatusException(HttpStatus.CONFLICT, "No industry evaluation"))
                .when(defenseEligibility).requireReady(group);
        assertStatus(409, () -> service.createPanel(40L, request(Phase.FINAL, 30L, 31L)));
        org.mockito.Mockito.reset(defenseEligibility);
        assertEquals(Phase.FINAL, service.createPanel(40L, request(Phase.FINAL, 30L, 31L)).phase());
    }

    @Test
    void evaluatorsMustBeIndependentFacultyInTheRightNumber() {
        assertStatus(400, () -> service.createPanel(40L, request(Phase.PRE_THESIS_1, 30L)));
        assertStatus(400, () -> service.createPanel(40L, request(Phase.PRE_THESIS_1, 30L, 30L)));
        assertStatus(400, () -> service.createPanel(40L, request(Phase.PRE_THESIS_1, 30L, 20L)));
        assertStatus(400, () -> service.createPanel(40L, request(Phase.PRE_THESIS_1, 30L, 1L)));
        verify(panels, never()).saveAndFlush(any());
    }

    // ---- scoring ----

    @Test
    void scoresStayHiddenUntilTheLastEvaluatorSubmits() {
        EvaluationPanel p = panel(Phase.PRE_THESIS_1, 1, 30L, 31L);
        AssignmentView first = service.submit(30L, p.getId(), sheet(70, true));
        assertTrue(first.submitted());
        assertNull(first.result());
        assertEquals(1, first.submittedCount());
        PanelView seenByCoordinator = service.coordinatorView().panels().get(0);
        assertNull(seenByCoordinator.result());
        assertTrue(seenByCoordinator.evaluators().get(0).submitted());
        assertNull(seenByCoordinator.evaluators().get(0).totalPercent());
        assertNull(seenByCoordinator.evaluators().get(0).convinced());

        AssignmentView last = service.submit(31L, p.getId(), sheet(65, true));
        assertEquals(EvaluationOutcome.PROMOTED, last.result().outcome());
        assertEquals(new BigDecimal("67.50"), last.result().averagePercent());
        assertEquals(70, service.coordinatorView().panels().get(0).evaluators().get(0).totalPercent());
    }

    @Test
    void aSubmittedSheetIsLocked() {
        EvaluationPanel p = panel(Phase.PRE_THESIS_1, 1, 30L, 31L);
        service.submit(30L, p.getId(), sheet(70, true));
        assertStatus(409, () -> service.submit(30L, p.getId(), sheet(90, true)));
        assertEquals(70, p.getEvaluators().get(0).total());
    }

    @Test
    void onlyPanelMembersScoreAndOnlyWithACompleteRubric() {
        EvaluationPanel p = panel(Phase.PRE_THESIS_1, 1, 30L, 31L);
        assertStatus(403, () -> service.submit(21L, p.getId(), sheet(70, true)));

        Map<String, Integer> missing = points(70);
        missing.remove("answers");
        assertStatus(400, () -> service.submit(30L, p.getId(), new SubmitScoresRequest(missing, true, null)));
        Map<String, Integer> tooHigh = points(70);
        tooHigh.put("problem", 21);
        assertStatus(400, () -> service.submit(30L, p.getId(), new SubmitScoresRequest(tooHigh, true, null)));
        Map<String, Integer> foreign = points(70);
        foreign.put("demo", 1);
        assertStatus(400, () -> service.submit(30L, p.getId(), new SubmitScoresRequest(foreign, true, null)));
        assertStatus(400, () -> service.submit(30L, p.getId(), new SubmitScoresRequest(points(70), false, " ")));
        assertFalse(p.getEvaluators().get(0).isSubmitted());
    }

    // ---- outcome ----

    private EvaluationOutcome outcome(Phase phase, SubmitScoresRequest a, SubmitScoresRequest b) {
        stored.clear();
        EvaluationPanel p = panel(phase, 1, 30L, 31L);
        service.submit(30L, p.getId(), a);
        return service.submit(31L, p.getId(), b).result().outcome();
    }

    @Test
    void sixtyPercentIsTheLimitForPromotion() {
        assertEquals(EvaluationOutcome.PROMOTED, outcome(Phase.PRE_THESIS_1, sheet(60, true), sheet(60, true)));
        assertEquals(EvaluationOutcome.NOT_PROMOTED, outcome(Phase.PRE_THESIS_2, sheet(60, true), sheet(59, true)));
    }

    @Test
    void aPanelWithoutAConvincedMajorityMarksThePhaseIncomplete() {
        assertEquals(EvaluationOutcome.INCOMPLETE, outcome(Phase.PRE_THESIS_1, sheet(90, true), sheet(90, false)));
        assertEquals(EvaluationOutcome.INCOMPLETE, outcome(Phase.FINAL, sheet(90, false), sheet(90, false)));
        verify(completion, never()).completeSupervision(any());
    }

    @Test
    void aCompletedFinalEndsTheSupervision() {
        assertEquals(EvaluationOutcome.COMPLETED, outcome(Phase.FINAL, sheet(80, true), sheet(75, true)));
        verify(completion).completeSupervision(10L);
    }

    // ---- changing the panel ----

    @Test
    void anEvaluatorWhoSubmittedCannotBeReplaced() {
        EvaluationPanel p = panel(Phase.PRE_THESIS_1, 1, 30L, 31L);
        service.submit(30L, p.getId(), sheet(70, true));
        assertStatus(409, () -> service.changeEvaluators(p.getId(), List.of(21L, 31L)));
        PanelView view = service.changeEvaluators(p.getId(), List.of(30L, 21L));
        assertEquals(List.of(30L, 21L), view.evaluators().stream().map(e -> e.userId()).toList());
        assertNull(view.result());
    }

    @Test
    void removingTheLastMissingEvaluatorReleasesTheResult() {
        EvaluationPanel p = panel(Phase.PRE_THESIS_1, 1, 30L, 31L, 21L);
        service.submit(30L, p.getId(), sheet(70, true));
        service.submit(31L, p.getId(), sheet(80, true));
        assertFalse(p.isReleased());
        assertNotNull(service.changeEvaluators(p.getId(), List.of(30L, 31L)).result());
        assertStatus(409, () -> service.changeEvaluators(p.getId(), List.of(30L, 21L)));
    }

    // ---- who may read ----

    @Test
    void membersAndPastSupervisorsReadResultsButOthersDoNot() {
        released(Phase.FINAL, 1, EvaluationOutcome.COMPLETED);
        assertEquals(1, service.groupResults(1L, 10L).size());
        assertStatus(403, () -> service.groupResults(21L, 10L));
        // the supervision has ended, but the allocation is still on record
        when(allocations.findByGroupIdInOrderByCreatedAtDesc(List.of(10L))).thenReturn(List.of(allocation));
        assertEquals(1, service.groupResults(20L, 10L).size());
    }
}
