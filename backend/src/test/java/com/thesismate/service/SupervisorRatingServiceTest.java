package com.thesismate.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.ArgumentCaptor;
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

import com.thesismate.dto.RatingDtos.RateableView;
import com.thesismate.dto.RatingDtos.SummaryView;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorRating;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.SupervisorRatingRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SupervisorRatingServiceTest {

    @Mock SupervisorRatingRepository ratings;
    @Mock AllocationRepository allocations;
    @Mock GroupMemberRepository members;
    @Mock AppUserRepository users;

    private SupervisorRatingService service;
    private AppUser student;
    private AppUser outsider;
    private AppUser supervisor;
    private AppUser coordinator;
    private StudentGroup group;
    private Allocation ended;
    private Allocation active;

    @BeforeEach
    void setUp() {
        service = new SupervisorRatingService(ratings, allocations, members, users, new EndedAllocationCompletionPolicy());
        student = person(1L, Role.STUDENT);
        outsider = person(2L, Role.STUDENT);
        supervisor = person(20L, Role.SUPERVISOR);
        coordinator = person(30L, Role.COORDINATOR);
        group = new StudentGroup(Track.THESIS, "Fall 2026", student);
        ReflectionTestUtils.setField(group, "id", 10L);
        ended = allocation(100L, true);
        active = allocation(101L, false);

        when(users.findById(1L)).thenReturn(Optional.of(student));
        when(users.findById(2L)).thenReturn(Optional.of(outsider));
        when(users.findById(20L)).thenReturn(Optional.of(supervisor));
        when(users.findById(30L)).thenReturn(Optional.of(coordinator));
        when(allocations.findById(100L)).thenReturn(Optional.of(ended));
        when(allocations.findById(101L)).thenReturn(Optional.of(active));
        when(members.existsByGroupIdAndMemberId(10L, 1L)).thenReturn(true);
        when(members.findByMemberId(1L)).thenReturn(List.of(new GroupMember(group, student)));
        when(allocations.findByGroupIdInOrderByCreatedAtDesc(anyCollection())).thenReturn(List.of(ended, active));
        when(ratings.findByStudentIdAndAllocationIdIn(eq(1L), anyCollection())).thenReturn(List.of());
    }

    private AppUser person(long id, Role role) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, role, "pw", null);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private Allocation allocation(long id, boolean finished) {
        SupervisionRequest r = new SupervisionRequest(group, supervisor, SupervisorRole.SUPERVISOR, "pitch", student,
                java.time.LocalDateTime.now().plusDays(3));
        Allocation a = new Allocation(group, supervisor, SupervisorRole.SUPERVISOR, "Fall 2026", r);
        ReflectionTestUtils.setField(a, "id", id);
        if (finished) {
            a.complete();
        }
        return a;
    }

    private SupervisorRating rating(int score, String comment) {
        return new SupervisorRating(ended, student, score, comment);
    }

    private void assertStatus(int expected, Executable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action);
        assertEquals(expected, ex.getStatusCode().value());
    }

    @Test
    void studentOfACompletedSupervisionCanRateIt() {
        service.rate(1L, 100L, 5, "  Very helpful  ");
        ArgumentCaptor<SupervisorRating> saved = ArgumentCaptor.forClass(SupervisorRating.class);
        verify(ratings).save(saved.capture());
        assertEquals(5, saved.getValue().getScore());
        assertEquals("Very helpful", saved.getValue().getComment());
        assertEquals(supervisor, saved.getValue().getSupervisor());
    }

    @Test
    void activeSupervisionCannotBeRatedYet() {
        assertStatus(409, () -> service.rate(1L, 101L, 4, null));
        verify(ratings, never()).save(any());
    }

    @Test
    void studentOutsideTheGroupCannotRate() {
        assertStatus(403, () -> service.rate(2L, 100L, 4, null));
    }

    @Test
    void onlyOneRatingPerSupervision() {
        when(ratings.existsByAllocationIdAndStudentId(100L, 1L)).thenReturn(true);
        assertStatus(409, () -> service.rate(1L, 100L, 4, null));
    }

    @Test
    void nonStudentCannotRate() {
        assertStatus(403, () -> service.rate(20L, 100L, 4, null));
    }

    @Test
    void scoreOutsideOneToFiveIsRejected() {
        assertStatus(400, () -> service.rate(1L, 100L, 6, null));
    }

    @Test
    void rateableListExplainsEachSupervision() {
        List<RateableView> list = service.rateable(1L);
        assertTrue(list.get(0).canRate());
        assertFalse(list.get(1).canRate());
        assertEquals("You can rate after the supervision is formally completed", list.get(1).note());
    }

    @Test
    void averageIsHiddenBelowTheMinimum() {
        when(ratings.findBySupervisorIdAndHiddenFalseOrderByCreatedAtDesc(20L))
                .thenReturn(List.of(rating(5, "Great"), rating(1, "Bad")));
        SummaryView s = service.summary(20L);
        assertEquals(2, s.ratingCount());
        assertNull(s.averageScore());
        assertTrue(s.comments().isEmpty());
    }

    @Test
    void averageIsShownFromTheMinimumAndRounded() {
        List<SupervisorRating> three = new ArrayList<>(List.of(rating(5, "Great"), rating(4, null), rating(4, "Good")));
        when(ratings.findBySupervisorIdAndHiddenFalseOrderByCreatedAtDesc(20L)).thenReturn(three);
        SummaryView s = service.summary(20L);
        assertEquals(4.3, s.averageScore());
        assertEquals(2, s.comments().size());
    }

    @Test
    void coordinatorHidesWithAReason() {
        SupervisorRating r = rating(1, "rude words");
        ReflectionTestUtils.setField(r, "id", 7L);
        when(ratings.findById(7L)).thenReturn(Optional.of(r));
        assertStatus(400, () -> service.hide(30L, 7L, " "));

        service.hide(30L, 7L, "Personal insult");

        assertTrue(r.isHidden());
        assertEquals("Personal insult", r.getHiddenReason());
        assertEquals(coordinator, r.getHiddenBy());
        assertStatus(409, () -> service.hide(30L, 7L, "again"));
    }

    @Test
    void summaryOfANonSupervisorIsNotFound() {
        assertStatus(404, () -> service.summary(1L));
    }
}
