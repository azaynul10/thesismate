package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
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
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.PeerEvaluationDtos.GroupResult;
import com.thesismate.dto.PeerEvaluationDtos.PeerEvaluationView;
import com.thesismate.dto.PeerEvaluationDtos.RatingInput;
import com.thesismate.dto.PeerEvaluationDtos.RoundView;
import com.thesismate.dto.PeerEvaluationDtos.SubmitRequest;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Milestone;
import com.thesismate.model.MilestoneTask;
import com.thesismate.model.PeerRating;
import com.thesismate.model.Phase;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.TaskSource;
import com.thesismate.model.TaskStatus;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.MilestoneRepository;
import com.thesismate.repository.MilestoneTaskRepository;
import com.thesismate.repository.PeerRatingRepository;
import com.thesismate.repository.StudentGroupRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PeerEvaluationServiceTest {

    /** Friday 18 December 2026. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-18T10:00:00Z"), ZoneId.of("UTC"));
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 18);

    @Mock AppUserRepository users;
    @Mock StudentGroupRepository groups;
    @Mock GroupMemberRepository members;
    @Mock AllocationRepository allocations;
    @Mock MilestoneRepository milestones;
    @Mock MilestoneTaskRepository tasks;
    @Mock PeerRatingRepository ratings;

    private PeerEvaluationService service;
    private AppUser alice;
    private AppUser bob;
    private AppUser carol;
    private AppUser outsider;
    private AppUser supervisor;
    private AppUser otherSupervisor;
    private StudentGroup group;
    private Milestone open;
    private Milestone closed;
    private final List<PeerRating> stored = new ArrayList<>();

    @BeforeEach
    void setUp() {
        GroupAccessService access = new GroupAccessService(users, groups, members, allocations);
        service = new PeerEvaluationService(ratings, milestones, tasks, members, allocations, access, CLOCK);

        alice = person(1L, Role.STUDENT);
        bob = person(2L, Role.STUDENT);
        carol = person(3L, Role.STUDENT);
        outsider = person(4L, Role.STUDENT);
        supervisor = person(20L, Role.SUPERVISOR);
        otherSupervisor = person(21L, Role.SUPERVISOR);
        for (AppUser u : List.of(alice, bob, carol, outsider, supervisor, otherSupervisor)) {
            when(users.findById(u.getId())).thenReturn(Optional.of(u));
        }
        group = new StudentGroup(Track.THESIS, "Fall 2026", alice);
        ReflectionTestUtils.setField(group, "id", 10L);
        when(groups.findById(10L)).thenReturn(Optional.of(group));
        setMembers(alice, bob, carol);

        // milestone 100 is due today (open), milestone 101 is due next week and has an open task (closed)
        open = milestone(100L, TODAY);
        closed = milestone(101L, TODAY.plusDays(7));
        when(milestones.findByGroup_IdOrderBySortOrderAscIdAsc(10L)).thenReturn(List.of(open, closed));
        when(tasks.findByMilestone_Group_Id(10L)).thenReturn(List.of());
        when(tasks.findByMilestone_Id(100L)).thenReturn(List.of());
        when(tasks.findByMilestone_Id(101L)).thenReturn(List.of(task(open, TaskStatus.TODO)));

        when(ratings.save(any(PeerRating.class))).thenAnswer(i -> {
            stored.add(i.getArgument(0));
            return i.getArgument(0);
        });
        when(ratings.findByMilestone_Group_IdAndRater_Id(10L, 1L)).thenAnswer(i -> stored.stream()
                .filter(r -> r.getRater().getId().equals(1L)).toList());
        when(ratings.findByMilestone_Group_Id(10L)).thenAnswer(i -> new ArrayList<>(stored));
    }

    private AppUser person(long id, Role role) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, role, "pw",
                role == Role.STUDENT ? "2000000" + id : null);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private void setMembers(AppUser... users) {
        List<GroupMember> list = new ArrayList<>();
        for (AppUser u : users) {
            list.add(new GroupMember(group, u));
        }
        when(members.findByGroupIdAndActiveTrue(10L)).thenReturn(list);
    }

    private Milestone milestone(long id, LocalDate due) {
        Milestone m = new Milestone(group, "Milestone " + id, null, Phase.PRE_THESIS_1, due, (int) id, false, null, alice);
        ReflectionTestUtils.setField(m, "id", id);
        when(milestones.findById(id)).thenReturn(Optional.of(m));
        return m;
    }

    private MilestoneTask task(Milestone m, TaskStatus status) {
        MilestoneTask t = new MilestoneTask(m, "Task", null, null, null, TaskSource.MANUAL, null, alice);
        if (status != TaskStatus.TODO) {
            t.changeStatus(status, LocalDateTime.of(2026, 12, 1, 9, 0));
        }
        return t;
    }

    private static RatingInput input(long ratee, int score) {
        return new RatingInput(ratee, score, score, score, score);
    }

    private void assertStatus(int expected, Executable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action);
        assertEquals(expected, ex.getStatusCode().value());
    }

    private PeerRating stored(Milestone m, AppUser rater, AppUser ratee, int score) {
        PeerRating r = new PeerRating(m, rater, ratee, score, score, score, score, LocalDateTime.of(2026, 12, 18, 9, 0));
        stored.add(r);
        return r;
    }

    // ---- the member's form ----

    @Test
    void memberSeesWhoIsStillOpenAndWhichMilestonesAreOpen() {
        PeerEvaluationView view = service.myRounds(1L, 10L);
        assertTrue(view.enabled());
        assertEquals(3, view.memberCount());
        assertEquals(2, view.rounds().size());
        RoundView first = view.rounds().get(0);
        assertTrue(first.open());
        assertTrue(first.canRate());
        assertEquals(2, first.teammates().size());
        assertTrue(first.teammates().stream().noneMatch(t -> t.userId().equals(1L)));
        RoundView second = view.rounds().get(1);
        assertFalse(second.open());
        assertFalse(second.canRate());
        assertTrue(second.note().startsWith("Opens when"));
    }

    @Test
    void completedMilestoneOpensBeforeItsDueDate() {
        when(tasks.findByMilestone_Group_Id(10L)).thenReturn(List.of(task(closed, TaskStatus.DONE)));
        PeerEvaluationView view = service.myRounds(1L, 10L);
        assertTrue(view.rounds().get(1).completed());
        assertTrue(view.rounds().get(1).open());
    }

    @Test
    void outsidersCannotSeeAGroupsForm() {
        assertStatus(403, () -> service.myRounds(4L, 10L));
        assertStatus(403, () -> service.myRounds(20L, 10L));
    }

    @Test
    void aSingleMemberGroupCannotRate() {
        setMembers(alice);
        PeerEvaluationView view = service.myRounds(1L, 10L);
        assertFalse(view.enabled());
        assertFalse(view.rounds().get(0).open());
        assertStatus(409, () -> service.submit(1L, 100L, new SubmitRequest(List.of(input(2L, 4)))));
    }

    // ---- submitting ----

    @Test
    void membersRateTeammatesOnce() {
        RoundView round = service.submit(1L, 100L, new SubmitRequest(List.of(input(2L, 4), input(3L, 5))));
        assertEquals(2, stored.size());
        assertEquals(1L, stored.get(0).getRater().getId());
        assertTrue(round.teammates().stream().allMatch(t -> t.rated()));
        assertFalse(round.canRate());
    }

    @Test
    void ratingsCanBeSplitOverTwoSubmissions() {
        service.submit(1L, 100L, new SubmitRequest(List.of(input(2L, 4))));
        when(ratings.existsByMilestone_IdAndRater_IdAndRatee_Id(100L, 1L, 2L)).thenReturn(true);
        RoundView round = service.submit(1L, 100L, new SubmitRequest(List.of(input(3L, 3))));
        assertEquals(2, stored.size());
        assertTrue(round.teammates().stream().allMatch(t -> t.rated()));
    }

    @Test
    void noSelfRating() {
        assertStatus(400, () -> service.submit(1L, 100L, new SubmitRequest(List.of(input(1L, 5)))));
        verify(ratings, never()).save(any());
    }

    @Test
    void onlyActiveGroupMembersCanBeRated() {
        assertStatus(400, () -> service.submit(1L, 100L, new SubmitRequest(List.of(input(4L, 5)))));
        verify(ratings, never()).save(any());
    }

    @Test
    void aTeammateCannotAppearTwiceInOneSubmission() {
        assertStatus(400, () -> service.submit(1L, 100L,
                new SubmitRequest(List.of(input(2L, 4), input(2L, 5)))));
        verify(ratings, never()).save(any());
    }

    @Test
    void oncePerMilestoneAndNothingIsSavedWhenOneRatingIsADuplicate() {
        when(ratings.existsByMilestone_IdAndRater_IdAndRatee_Id(100L, 1L, 3L)).thenReturn(true);
        assertStatus(409, () -> service.submit(1L, 100L, new SubmitRequest(List.of(input(2L, 4), input(3L, 5)))));
        verify(ratings, never()).save(any());
    }

    @Test
    void closedMilestonesRefuseRatings() {
        assertStatus(409, () -> service.submit(1L, 101L, new SubmitRequest(List.of(input(2L, 4)))));
        verify(ratings, never()).save(any());
    }

    @Test
    void nonMembersAndSupervisorsCannotRate() {
        assertStatus(403, () -> service.submit(4L, 100L, new SubmitRequest(List.of(input(2L, 4)))));
        assertStatus(403, () -> service.submit(20L, 100L, new SubmitRequest(List.of(input(2L, 4)))));
    }

    @Test
    void disbandedGroupsRefuseRatings() {
        group.disband();
        assertStatus(409, () -> service.submit(1L, 100L, new SubmitRequest(List.of(input(2L, 4)))));
    }

    @Test
    void unknownMilestoneIs404() {
        assertStatus(404, () -> service.submit(1L, 999L, new SubmitRequest(List.of(input(2L, 4)))));
    }

    @Test
    void savedRatingKeepsTheFourScores() {
        service.submit(1L, 100L, new SubmitRequest(List.of(new RatingInput(2L, 5, 4, 3, 2))));
        ArgumentCaptor<PeerRating> saved = ArgumentCaptor.forClass(PeerRating.class);
        verify(ratings, times(1)).save(saved.capture());
        assertEquals(5, saved.getValue().getContribution());
        assertEquals(4, saved.getValue().getReliability());
        assertEquals(3, saved.getValue().getCommunication());
        assertEquals(2, saved.getValue().getQuality());
        assertEquals(LocalDateTime.of(2026, 12, 18, 10, 0), saved.getValue().getSubmittedAt());
    }

    // ---- the supervisor's aggregates ----

    private void supervises(AppUser s) {
        Allocation a = new Allocation(group, s, com.thesismate.model.SupervisorRole.SUPERVISOR, "Fall 2026", null);
        when(allocations.findBySupervisorIdAndStatus(s.getId(), Allocation.Status.ACTIVE)).thenReturn(List.of(a));
    }

    @Test
    void supervisorSeesOnlyAggregatesAndHidesResultsWithTooFewRaters() {
        supervises(supervisor);
        stored(open, bob, alice, 4);      // alice rated by one teammate only
        stored(open, carol, bob, 2);
        stored(open, alice, bob, 3);      // bob rated by two teammates
        GroupResult result = service.forSupervisor(20L).get(0);

        assertEquals(10L, result.groupId());
        assertEquals(3, result.memberCount());
        assertEquals(2, result.requiredRaters());
        var ms = result.milestones().get(0);
        assertEquals(3, ms.raterCount());
        var aliceResult = ms.students().stream().filter(s -> s.userId().equals(1L)).findFirst().orElseThrow();
        assertTrue(aliceResult.hidden());
        assertNull(aliceResult.average());
        var bobResult = ms.students().stream().filter(s -> s.userId().equals(2L)).findFirst().orElseThrow();
        assertFalse(bobResult.hidden());
        assertEquals(2.5, bobResult.average());
        assertFalse(bobResult.flagged());
    }

    @Test
    void lowContributorsAreFlaggedInTheOverallResult() {
        supervises(supervisor);
        stored(open, alice, carol, 2);
        stored(open, bob, carol, 1);
        stored(open, bob, alice, 5);
        stored(open, carol, alice, 4);
        GroupResult result = service.forSupervisor(20L).get(0);
        var carolResult = result.overall().stream().filter(s -> s.userId().equals(3L)).findFirst().orElseThrow();
        assertEquals(1.5, carolResult.average());
        assertTrue(carolResult.flagged());
        assertEquals(1, result.flaggedCount());
        var aliceResult = result.overall().stream().filter(s -> s.userId().equals(1L)).findFirst().orElseThrow();
        assertFalse(aliceResult.flagged());
    }

    @Test
    void overallResultIgnoresMilestonesStillBelowThePrivacyMinimum() {
        supervises(supervisor);
        stored(open, alice, carol, 5);
        stored(open, bob, carol, 5);
        stored(closed, alice, carol, 1);   // only one rater in this milestone: hidden, not in the overall
        GroupResult result = service.forSupervisor(20L).get(0);
        var carolResult = result.overall().stream().filter(s -> s.userId().equals(3L)).findFirst().orElseThrow();
        assertEquals(5.0, carolResult.average());
        assertEquals(2, carolResult.raters());
    }

    @Test
    void aTwoMemberGroupShowsResultsAfterTheOneTeammateRated() {
        setMembers(alice, bob);
        supervises(supervisor);
        stored(open, alice, bob, 2);
        GroupResult result = service.forSupervisor(20L).get(0);
        assertEquals(1, result.requiredRaters());
        var bobResult = result.overall().stream().filter(s -> s.userId().equals(2L)).findFirst().orElseThrow();
        assertFalse(bobResult.hidden());
        assertTrue(bobResult.flagged());
    }

    @Test
    void milestonesWithoutRatingsAreLeftOut() {
        supervises(supervisor);
        assertTrue(service.forSupervisor(20L).get(0).milestones().isEmpty());
    }

    @Test
    void supervisorsOnlySeeTheirOwnGroupsAndStudentsSeeNothing() {
        when(allocations.findBySupervisorIdAndStatus(21L, Allocation.Status.ACTIVE)).thenReturn(List.of());
        assertTrue(service.forSupervisor(21L).isEmpty());
        assertStatus(403, () -> service.forSupervisor(1L));
    }
}
