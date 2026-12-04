package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.NotificationType;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.repository.SupervisionRequestRepository;
import com.thesismate.repository.TopicPostRepository;

import jakarta.persistence.EntityManager;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SupervisionRequestNotificationTest {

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

    @BeforeEach
    void setUp() {
        service = new SupervisionRequestService(users, groups, members, requests, allocations, lookup, em,
                topicPosts, events);
        leader = person(1L, "20000001", Role.STUDENT);
        supervisor = person(20L, null, Role.SUPERVISOR);
        group = new StudentGroup(Track.THESIS, SEMESTER, leader);
        ReflectionTestUtils.setField(group, "id", 10L);

        when(users.findById(20L)).thenReturn(Optional.of(supervisor));
        when(groups.findByIdForUpdate(10L)).thenReturn(Optional.of(group));
        when(lookup.tracksFor(20L)).thenReturn(EnumSet.allOf(Track.class));
        when(lookup.capacityFor(20L, SEMESTER)).thenReturn(2);
        when(members.findByGroupIdAndActiveTrue(10L)).thenReturn(List.of(new GroupMember(group, leader)));
        when(requests.save(any(SupervisionRequest.class))).thenAnswer(i -> i.getArgument(0));
    }

    private AppUser person(long id, String studentId, Role role) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, role, "pw", studentId);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private SupervisionRequest pendingRequest() {
        SupervisionRequest r = new SupervisionRequest(group, supervisor, SupervisorRole.SUPERVISOR,
                "Our idea", leader, LocalDateTime.now().plusDays(3));
        ReflectionTestUtils.setField(r, "id", 50L);
        when(requests.findById(50L)).thenReturn(Optional.of(r));
        return r;
    }

    private List<NotificationRequestedEvent> published() {
        ArgumentCaptor<NotificationRequestedEvent> captor = ArgumentCaptor.forClass(NotificationRequestedEvent.class);
        verify(events, atLeastOnce()).publishEvent(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void sendingARequestNotifiesTheSupervisor() {
        service.sendRequest(1L, 10L, 20L, SupervisorRole.SUPERVISOR, "Our idea");
        List<NotificationRequestedEvent> sent = published();
        assertEquals(1, sent.size());
        assertEquals(20L, sent.get(0).recipientId());
        assertEquals(NotificationType.SUPERVISION_REQUEST, sent.get(0).type());
    }

    @Test
    void withdrawingARequestNotifiesTheSupervisor() {
        pendingRequest();
        service.withdraw(1L, 50L);
        assertEquals(20L, published().get(0).recipientId());
    }

    @Test
    void rejectingARequestNotifiesTheGroup() {
        pendingRequest();
        service.reject(20L, 50L, "No capacity for this topic");
        List<NotificationRequestedEvent> sent = published();
        assertEquals(1L, sent.get(0).recipientId());
        assertEquals(NotificationType.SUPERVISION_DECISION, sent.get(0).type());
    }
}