package com.thesismate.service;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.mockito.Mock;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.MatchResultView;
import com.thesismate.dto.SupervisorMatchView;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorCapacity;
import com.thesismate.model.SupervisorProfile;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.repository.SupervisionRequestRepository;
import com.thesismate.repository.SupervisorCapacityRepository;
import com.thesismate.repository.SupervisorProfileRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SupervisorMatchingServiceTest {

    private static final String SEMESTER = "Spring 2027";

    @Mock AppUserRepository users;
    @Mock StudentGroupRepository groups;
    @Mock GroupMemberRepository members;
    @Mock AllocationRepository allocations;
    @Mock SupervisorProfileRepository profiles;
    @Mock SupervisorCapacityRepository capacities;
    @Mock AllocationCountProvider allocationCounts;
    @Mock SupervisionRequestRepository requests;

    private SupervisorMatchingService service;
    private StudentGroup group;
    private final List<SupervisorProfile> allProfiles = new ArrayList<>();
    private final List<SupervisorCapacity> allCapacities = new ArrayList<>();
    private final List<Object[]> pending = new ArrayList<>();

    @BeforeEach
    void setUp() {
        GroupAccessService access = new GroupAccessService(users, groups, members, allocations);
        service = new SupervisorMatchingService(access, profiles, capacities, allocationCounts, allocations, requests);

        AppUser leader = person(1L, Role.STUDENT, "Student 1");
        group = new StudentGroup(Track.THESIS, SEMESTER, leader);
        ReflectionTestUtils.setField(group, "id", 10L);
        when(users.findById(1L)).thenReturn(Optional.of(leader));
        when(groups.findById(10L)).thenReturn(Optional.of(group));
        when(members.findByGroupIdAndActiveTrue(10L)).thenReturn(List.of(new GroupMember(group, leader)));

        // A: thesis, ML + NLP, 1 of 2 free, 1 pending request
        supervisor(20L, 1L, "Dr. Alam", EnumSet.of(Track.THESIS), Set.of("Machine Learning", "NLP"), 2, 1, 1);
        // B: thesis, computer vision, 3 of 3 free, no pending requests
        supervisor(21L, 2L, "Dr. Bari", EnumSet.of(Track.THESIS), Set.of("Computer Vision"), 3, 0, 0);
        // C: project only -> excluded
        supervisor(22L, 3L, "Dr. Chowdhury", EnumSet.of(Track.PROJECT), Set.of("Machine Learning"), 3, 0, 0);
        // D: thesis but full -> excluded
        supervisor(23L, 4L, "Dr. Das", EnumSet.of(Track.THESIS), Set.of("NLP"), 1, 1, 0);
        // E: thesis, already this group's supervisor -> excluded
        supervisor(24L, 5L, "Dr. Eva", EnumSet.of(Track.THESIS), Set.of("NLP"), 3, 1, 0);
        when(allocations.existsByGroupIdAndSupervisorIdAndStatus(10L, 24L, Allocation.Status.ACTIVE)).thenReturn(true);

        when(profiles.findAll()).thenReturn(allProfiles);
        when(capacities.findBySemester(SEMESTER)).thenReturn(allCapacities);
        when(requests.countPerSupervisor(SupervisionRequest.Status.PENDING)).thenReturn(pending);
    }

    private AppUser person(long id, Role role, String name) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", name, role, "pw", null);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private void supervisor(long userId, long profileId, String name, Set<Track> tracks, Set<String> areas,
                            int capacity, long used, long pendingCount) {
        SupervisorProfile p = new SupervisorProfile(person(userId, Role.SUPERVISOR, name), "bio", "07A-01C");
        ReflectionTestUtils.setField(p, "id", profileId);
        p.setTracks(tracks);
        p.setResearchAreas(areas);
        allProfiles.add(p);
        allCapacities.add(new SupervisorCapacity(p, SEMESTER, capacity));
        when(allocationCounts.countActiveAllocations(userId, SEMESTER)).thenReturn(used);
        if (pendingCount > 0) {
            pending.add(new Object[] {userId, pendingCount});
        }
    }

    private void assertStatus(int expected, Executable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action);
        assertEquals(expected, ex.getStatusCode().value());
    }

    @Test
    void onlyEligibleSupervisorsAreRankedAndTheOthersAreExplained() {
        MatchResultView result = service.match(1L, 10L, List.of("Machine Learning", "NLP"));

        assertEquals(List.of("Dr. Alam", "Dr. Bari"), result.ranked().stream().map(SupervisorMatchView::fullName).toList());
        assertEquals(3, result.excluded().size());
        assertEquals("Does not supervise the THESIS track", result.excluded().get(0).reason());
        assertTrue(result.excluded().get(1).reason().startsWith("No free slots in Spring 2027 (1 of 1 used)"));
        assertEquals("Already supervises your group", result.excluded().get(2).reason());
    }

    @Test
    void scoreFollowsTheDocumentedFormula() {
        MatchResultView result = service.match(1L, 10L, List.of("Machine Learning", "NLP"));
        SupervisorMatchView alam = result.ranked().get(0);
        // 50 x 2/2 + 30 x 1/2 + 20 x 1/(1+1) = 50 + 15 + 10
        assertEquals(75, alam.score());
        assertEquals(1, alam.rank());
        assertEquals(List.of(50.0, 15.0, 10.0), alam.breakdown().stream().map(SupervisorMatchView.ScorePart::points).toList());
        assertEquals(List.of("Machine Learning", "NLP"), alam.matchedInterests());
        SupervisorMatchView bari = result.ranked().get(1);
        // 0 + 30 x 3/3 + 20 x 1/(1+0)
        assertEquals(50, bari.score());
    }

    @Test
    void withoutInterestsTheRankingUsesCapacityAndWorkloadOnly() {
        MatchResultView result = service.match(1L, 10L, null);
        assertEquals("Dr. Bari", result.ranked().get(0).fullName());
        assertEquals(0.0, result.ranked().get(0).breakdown().get(0).points());
        assertTrue(result.interests().isEmpty());
    }

    @Test
    void interestsMatchWholeWordsCaseInsensitively() {
        assertTrue(SupervisorMatchingService.phraseMatches("learning", "Machine Learning"));
        assertTrue(SupervisorMatchingService.phraseMatches("nlp", "NLP"));
        assertTrue(SupervisorMatchingService.phraseMatches("Deep Learning for Vision", "Deep Learning"));
        assertFalse(SupervisorMatchingService.phraseMatches("AI", "Blockchain"));
        assertFalse(SupervisorMatchingService.phraseMatches("Vision", "Machine Learning"));
    }

    @Test
    void duplicateAndBlankInterestsAreIgnored() {
        MatchResultView result = service.match(1L, 10L, List.of(" NLP ", "nlp", "", "Machine Learning"));
        assertEquals(List.of("NLP", "Machine Learning"), result.interests());
    }

    @Test
    void tooManyInterestsIsABadRequest() {
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            many.add("topic " + i);
        }
        assertStatus(400, () -> service.match(1L, 10L, many));
    }

    @Test
    void outsiderCannotSeeTheGroupsMatches() {
        AppUser outsider = person(2L, Role.STUDENT, "Student 2");
        when(users.findById(2L)).thenReturn(Optional.of(outsider));
        assertStatus(403, () -> service.match(2L, 10L, List.of("NLP")));
    }

    @Test
    void disbandedGroupGetsNoMatches() {
        group.disband();
        assertStatus(409, () -> service.match(1L, 10L, List.of("NLP")));
    }
}
