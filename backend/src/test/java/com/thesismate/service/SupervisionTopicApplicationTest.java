package com.thesismate.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.TopicPost;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.repository.SupervisionRequestRepository;
import com.thesismate.repository.TopicPostRepository;

import jakarta.persistence.EntityManager;

/** F5 rules inside the F7 workflow: applying to a topic post and accepting the last position. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SupervisionTopicApplicationTest {

    private static final String SEMESTER = "Spring 2027";

    @Mock AppUserRepository users;
    @Mock StudentGroupRepository groups;
    @Mock GroupMemberRepository members;
    @Mock SupervisionRequestRepository requests;
    @Mock AllocationRepository allocations;
    @Mock SupervisorCapacityLookup lookup;
    @Mock EntityManager em;
    @Mock TopicPostRepository topicPosts;
    @Mock ApplicationEventPublisher events;

    private SupervisionRequestService service;
    private AppUser leader;
    private AppUser supervisor;
    private StudentGroup group;
    private TopicPost post;

    @BeforeEach
    void setUp() {
        service = new SupervisionRequestService(users, groups, members, requests, allocations, lookup, em,
                topicPosts, events);
        leader = person(1L, Role.STUDENT);
        supervisor = person(20L, Role.SUPERVISOR);
        group = new StudentGroup(Track.THESIS, SEMESTER, leader);
        ReflectionTestUtils.setField(group, "id", 10L);
        post = new TopicPost(supervisor, Track.THESIS, SEMESTER, "Bangla NLP", "Build a Bangla QA dataset",
                null, 1, LocalDate.now().plusDays(10));
        ReflectionTestUtils.setField(post, "id", 5L);

        when(users.findById(1L)).thenReturn(Optional.of(leader));
        when(users.findById(20L)).thenReturn(Optional.of(supervisor));
        when(groups.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(topicPosts.findByIdForUpdate(5L)).thenReturn(Optional.of(post));
        when(lookup.tracksFor(20L)).thenReturn(EnumSet.allOf(Track.class));
        when(lookup.capacityFor(20L, SEMESTER)).thenReturn(3);
        when(requests.save(any(SupervisionRequest.class))).thenAnswer(i -> i.getArgument(0));
    }

    private AppUser person(long id, Role role) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, role, "pw", null);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private SupervisionRequest topicRequest(long id) {
        SupervisionRequest r = new SupervisionRequest(group, supervisor, SupervisorRole.SUPERVISOR,
                "We want this topic", leader, LocalDateTime.now().plusDays(5));
        r.linkTopic(post);
        ReflectionTestUtils.setField(r, "id", id);
        when(requests.findById(id)).thenReturn(Optional.of(r));
        return r;
    }

    private void assertStatus(int expected, Executable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action);
        assertEquals(expected, ex.getStatusCode().value());
    }

    @Test
    void applicationIsSavedWithTheTopicLinked() {
        var response = service.sendRequest(1L, 10L, 20L, SupervisorRole.SUPERVISOR, "Pitch", 5L);
        ArgumentCaptor<SupervisionRequest> saved = ArgumentCaptor.forClass(SupervisionRequest.class);
        verify(requests).save(saved.capture());
        assertEquals(post, saved.getValue().getTopicPost());
        assertEquals(5L, response.topicPostId());
        assertEquals("Bangla NLP", response.topicTitle());
    }

    @Test
    void cannotApplyToAnotherSupervisorsTopic() {
        AppUser other = person(21L, Role.SUPERVISOR);
        when(users.findById(21L)).thenReturn(Optional.of(other));
        when(lookup.tracksFor(21L)).thenReturn(EnumSet.allOf(Track.class));
        when(lookup.capacityFor(21L, SEMESTER)).thenReturn(3);
        assertStatus(400, () -> service.sendRequest(1L, 10L, 21L, SupervisorRole.SUPERVISOR, "Pitch", 5L));
    }

    @Test
    void topicApplicationMustAskForTheMainSupervisorRole() {
        assertStatus(400, () -> service.sendRequest(1L, 10L, 20L, SupervisorRole.CO_SUPERVISOR, "Pitch", 5L));
    }

    @Test
    void trackMustMatch() {
        ReflectionTestUtils.setField(post, "track", Track.PROJECT);
        assertStatus(400, () -> service.sendRequest(1L, 10L, 20L, SupervisorRole.SUPERVISOR, "Pitch", 5L));
    }

    @Test
    void cannotApplyAfterTheDeadline() {
        ReflectionTestUtils.setField(post, "deadline", LocalDate.now().minusDays(1));
        assertStatus(409, () -> service.sendRequest(1L, 10L, 20L, SupervisorRole.SUPERVISOR, "Pitch", 5L));
        verify(requests, never()).save(any());
    }

    @Test
    void cannotApplyWhenAllPositionsAreTaken() {
        when(requests.countByTopicPostIdAndStatus(5L, SupervisionRequest.Status.ACCEPTED)).thenReturn(1L);
        assertStatus(409, () -> service.sendRequest(1L, 10L, 20L, SupervisorRole.SUPERVISOR, "Pitch", 5L));
    }

    @Test
    void cannotApplyToAClosedPost() {
        post.close();
        assertStatus(409, () -> service.sendRequest(1L, 10L, 20L, SupervisorRole.SUPERVISOR, "Pitch", 5L));
    }

    @Test
    void acceptingTheLastPositionFillsThePostAndWithdrawsOtherApplications() {
        SupervisionRequest request = topicRequest(100L);
        SupervisionRequest other = new SupervisionRequest(new StudentGroup(Track.THESIS, SEMESTER, leader),
                supervisor, SupervisorRole.SUPERVISOR, "Us too", leader, LocalDateTime.now().plusDays(5));
        ReflectionTestUtils.setField(other, "id", 101L);
        when(requests.findByTopicPostIdAndStatus(5L, SupervisionRequest.Status.PENDING))
                .thenReturn(List.of(request, other));

        service.accept(20L, 100L);

        verify(allocations).save(any(Allocation.class));
        assertEquals(SupervisionRequest.Status.ACCEPTED, request.getStatus());
        assertEquals(TopicPost.Status.FILLED, post.getStatus());
        assertEquals(SupervisionRequest.Status.WITHDRAWN, other.getStatus());
    }

    @Test
    void cannotAcceptWhenThePostIsAlreadyFull() {
        topicRequest(100L);
        when(requests.countByTopicPostIdAndStatus(5L, SupervisionRequest.Status.ACCEPTED)).thenReturn(1L);
        assertStatus(409, () -> service.accept(20L, 100L));
        verify(allocations, never()).save(any());
    }

    @Test
    void cannotAcceptAfterThePostWasClosed() {
        topicRequest(100L);
        post.close();
        assertStatus(409, () -> service.accept(20L, 100L));
    }
}