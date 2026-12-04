package com.thesismate.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.TopicPostRequest;
import com.thesismate.dto.TopicPostView;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.StudentRecord;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.TopicPost;
import com.thesismate.model.Track;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.StudentRecordRepository;
import com.thesismate.repository.SupervisionRequestRepository;
import com.thesismate.repository.TopicPostRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TopicBoardServiceTest {

    private static final String SEMESTER = "Spring 2027";
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 4);

    @Mock TopicPostRepository posts;
    @Mock SupervisionRequestRepository requests;
    @Mock AppUserRepository users;
    @Mock GroupMemberRepository members;
    @Mock StudentRecordRepository records;
    @Mock SupervisorCapacityLookup lookup;
    @Mock SupervisionRequestService supervision;

    private TopicBoardService service;
    private AppUser supervisor;
    private AppUser leader;
    private AppUser member;
    private StudentGroup group;
    private TopicPost post;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-04T06:00:00Z"), ZoneId.of("Asia/Dhaka"));
        service = new TopicBoardService(posts, requests, users, members, records, new EligibilityService(),
                lookup, supervision, clock);
        supervisor = person(20L, null, Role.SUPERVISOR);
        leader = person(1L, "20000001", Role.STUDENT);
        member = person(2L, "20000002", Role.STUDENT);
        group = new StudentGroup(Track.THESIS, SEMESTER, leader);
        ReflectionTestUtils.setField(group, "id", 10L);
        post = new TopicPost(supervisor, Track.THESIS, SEMESTER, "Bangla NLP", "Build a QA dataset",
                "Python", 2, TODAY.plusDays(7));
        ReflectionTestUtils.setField(post, "id", 5L);

        when(users.findById(20L)).thenReturn(Optional.of(supervisor));
        when(users.findById(1L)).thenReturn(Optional.of(leader));
        when(users.findById(2L)).thenReturn(Optional.of(member));
        when(lookup.tracksFor(20L)).thenReturn(EnumSet.of(Track.THESIS, Track.PROJECT));
        when(posts.save(any(TopicPost.class))).thenAnswer(i -> i.getArgument(0));
        when(posts.findById(5L)).thenReturn(Optional.of(post));
        when(posts.findBySemesterOrderByDeadlineAscIdAsc(SEMESTER)).thenReturn(List.of(post));
        when(requests.countPerTopicPost(anyCollection(), any())).thenReturn(List.of());

        GroupMember leaderMembership = new GroupMember(group, leader);
        GroupMember memberMembership = new GroupMember(group, member);
        when(members.findByMemberIdAndActiveTrue(1L)).thenReturn(Optional.of(leaderMembership));
        when(members.findByMemberIdAndActiveTrue(2L)).thenReturn(Optional.of(memberMembership));
        when(members.findByGroupIdAndActiveTrue(10L)).thenReturn(List.of(leaderMembership, memberMembership));
        record("20000001", 100, "3.50");
        record("20000002", 90, "3.20");
    }

    private AppUser person(long id, String studentId, Role role) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, role, "pw", studentId);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private void record(String studentId, int credits, String cgpa) {
        when(records.findByStudentId(studentId))
                .thenReturn(Optional.of(new StudentRecord(studentId, credits, new BigDecimal(cgpa), 99L)));
    }

    private TopicPostRequest request(Track track, int positions, LocalDate deadline) {
        return new TopicPostRequest(track, SEMESTER, "Bangla NLP", "Build a QA dataset", "Python", positions, deadline);
    }

    private void assertStatus(int expected, Executable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action);
        assertEquals(expected, ex.getStatusCode().value());
    }

    // ---- supervisor side ----

    @Test
    void supervisorCreatesAnOpenPost() {
        TopicPostView view = service.create(20L, request(Track.THESIS, 2, TODAY.plusDays(7)));
        assertEquals("OPEN", view.status());
        assertEquals(2, view.remainingPositions());
        assertNull(view.applyBlockers());
    }

    @Test
    void internshipPostsAreRejected() {
        assertStatus(400, () -> service.create(20L, request(Track.INTERNSHIP, 1, TODAY.plusDays(7))));
    }

    @Test
    void supervisorMustSuperviseTheTrack() {
        when(lookup.tracksFor(20L)).thenReturn(EnumSet.of(Track.PROJECT));
        assertStatus(400, () -> service.create(20L, request(Track.THESIS, 2, TODAY.plusDays(7))));
    }

    @Test
    void deadlineCannotBeInThePast() {
        assertStatus(400, () -> service.create(20L, request(Track.THESIS, 2, TODAY.minusDays(1))));
    }

    @Test
    void onlyTheAuthorCanEditOrClose() {
        assertStatus(403, () -> service.update(21L, 5L, request(Track.THESIS, 3, TODAY.plusDays(7))));
        assertStatus(403, () -> service.close(21L, 5L));
    }

    @Test
    void positionsCannotDropBelowAcceptedGroups() {
        when(requests.countByTopicPostIdAndStatus(5L, SupervisionRequest.Status.ACCEPTED)).thenReturn(2L);
        assertStatus(409, () -> service.update(20L, 5L, request(Track.THESIS, 1, TODAY.plusDays(7))));
    }

    @Test
    void trackCannotChangeAfterPosting() {
        assertStatus(400, () -> service.update(20L, 5L, request(Track.PROJECT, 2, TODAY.plusDays(7))));
    }

    @Test
    void raisingPositionsReopensAFilledPost() {
        when(requests.countByTopicPostIdAndStatus(5L, SupervisionRequest.Status.ACCEPTED)).thenReturn(2L);
        post.syncFilled(2);
        assertEquals(TopicPost.Status.FILLED, post.getStatus());

        TopicPostView view = service.update(20L, 5L, request(Track.THESIS, 3, TODAY.plusDays(7)));

        assertEquals("OPEN", view.status());
        assertEquals(1, view.remainingPositions());
    }

    @Test
    void closingWithdrawsPendingApplications() {
        SupervisionRequest pending = new SupervisionRequest(group, supervisor, SupervisorRole.SUPERVISOR,
                "Pitch", leader, TODAY.plusDays(3).atStartOfDay());
        when(requests.findByTopicPostIdAndStatus(5L, SupervisionRequest.Status.PENDING)).thenReturn(List.of(pending));

        TopicPostView view = service.close(20L, 5L);

        assertEquals("CLOSED", view.status());
        assertEquals(SupervisionRequest.Status.WITHDRAWN, pending.getStatus());
    }

    // ---- student side ----

    @Test
    void eligibleLeaderSeesNoBlockers() {
        TopicPostView view = service.board(1L, SEMESTER, null, false).get(0);
        assertTrue(view.applyBlockers().isEmpty());
    }

    @Test
    void nonLeaderIsToldOnlyTheLeaderCanApply() {
        TopicPostView view = service.board(2L, SEMESTER, null, false).get(0);
        assertEquals(List.of("Only your group leader can apply"), view.applyBlockers());
    }

    @Test
    void memberBelowThesisCgpaBlocksTheGroup() {
        record("20000002", 90, "2.80");
        TopicPostView view = service.board(1L, SEMESTER, null, false).get(0);
        assertEquals(1, view.applyBlockers().size());
        assertTrue(view.applyBlockers().get(0).startsWith("User 2: A CGPA of at least 3.00"));
    }

    @Test
    void wrongTrackIsReported() {
        ReflectionTestUtils.setField(group, "track", Track.PROJECT);
        TopicPostView view = service.board(1L, SEMESTER, null, false).get(0);
        assertTrue(view.applyBlockers().contains("This post is for the THESIS track, your group is PROJECT"));
    }

    @Test
    void postPastDeadlineShowsAsExpiredAndOpenOnlyHidesIt() {
        ReflectionTestUtils.setField(post, "deadline", TODAY.minusDays(1));
        assertEquals("EXPIRED", service.board(1L, SEMESTER, null, false).get(0).status());
        assertTrue(service.board(1L, SEMESTER, null, true).isEmpty());
    }

    @Test
    void postWithAllPositionsAcceptedShowsAsFilled() {
        when(requests.countPerTopicPost(anyCollection(), eq(SupervisionRequest.Status.ACCEPTED)))
                .thenReturn(List.<Object[]>of(new Object[] {5L, 2L}));
        TopicPostView view = service.board(1L, SEMESTER, null, false).get(0);
        assertEquals("FILLED", view.status());
        assertEquals(0, view.remainingPositions());
    }

    @Test
    void eligibleLeaderApplyGoesThroughTheF7Workflow() {
        service.apply(1L, 5L, "We have a dataset ready");
        verify(supervision).sendRequest(1L, 10L, 20L, SupervisorRole.SUPERVISOR, "We have a dataset ready", 5L);
    }

    @Test
    void blockedApplyNeverReachesF7() {
        assertStatus(409, () -> service.apply(2L, 5L, "Pitch"));
        verify(supervision, never()).sendRequest(any(), any(), any(), any(), any(), any());
    }

    @Test
    void studentWithoutAGroupIsBlocked() {
        when(members.findByMemberIdAndActiveTrue(1L)).thenReturn(Optional.empty());
        assertStatus(409, () -> service.apply(1L, 5L, "Pitch"));
    }
}
