package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.RegisteredTopicView;
import com.thesismate.dto.SimilarityResultView;
import com.thesismate.dto.TopicRegistrationResult;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.RegisteredTopic;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.TopicPost;
import com.thesismate.model.Track;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.RegisteredTopicRepository;
import com.thesismate.repository.TopicPostRepository;

/** F14: rules of the topic similarity service, with the repositories replaced by mocks. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TopicSimilarityServiceTest {

    private static final String SEMESTER = "Spring 2027";
    private static final String TITLE = "Phishing email detection with machine learning";
    private static final String ABSTRACT = "We classify phishing emails using retrieval augmented generation and a language model.";
    private static final String OTHER_TITLE = "Bangla speech recognition for rural farmers";
    private static final String OTHER_ABSTRACT = "A voice assistant that answers crop questions in spoken Bangla.";

    @Mock AppUserRepository users;
    @Mock GroupMemberRepository members;
    @Mock RegisteredTopicRepository registered;
    @Mock TopicPostRepository posts;

    private TopicSimilarityService service;
    private AppUser student;
    private StudentGroup group;
    private List<RegisteredTopic> stored;

    @BeforeEach
    void setUp() {
        service = new TopicSimilarityService(users, members, registered, posts);
        student = person(1L, Role.STUDENT);
        group = group(10L, Track.THESIS);
        stored = new ArrayList<>();
        when(users.findById(1L)).thenReturn(Optional.of(student));
        when(members.findByMemberIdAndActiveTrue(1L)).thenReturn(Optional.of(new GroupMember(group, student)));
        when(registered.findAllByOrderByIdAsc()).thenAnswer(i -> stored);
        when(registered.findByGroup_Id(any())).thenReturn(Optional.empty());
        when(registered.save(any(RegisteredTopic.class))).thenAnswer(i -> i.getArgument(0));
        when(posts.findAll()).thenReturn(List.of());
    }

    // ---------- check ----------

    @Test
    void similarRegisteredTopicIsRankedFirstAndRaisesTheWarning() {
        stored.add(topic(20L, Track.THESIS, OTHER_TITLE, OTHER_ABSTRACT));
        stored.add(topic(21L, Track.THESIS, TITLE, ABSTRACT));

        SimilarityResultView result = service.check(1L, TITLE, ABSTRACT);

        assertEquals(2, result.comparedWith());
        assertEquals(1, result.matches().size());
        assertEquals(TITLE, result.matches().get(0).title());
        assertEquals("REGISTERED_TOPIC", result.matches().get(0).source());
        assertEquals(100, result.matches().get(0).scorePercent());
        assertEquals("HIGH", result.matches().get(0).level());
        assertTrue(result.warning());
    }

    @Test
    void unrelatedTopicsAreNotShownAndGiveNoWarning() {
        stored.add(topic(20L, Track.THESIS, OTHER_TITLE, OTHER_ABSTRACT));

        SimilarityResultView result = service.check(1L, TITLE, ABSTRACT);

        assertEquals(1, result.comparedWith());
        assertTrue(result.matches().isEmpty());
        assertFalse(result.warning());
    }

    @Test
    void noExistingTopicsGivesAnEmptyResult() {
        SimilarityResultView result = service.check(1L, TITLE, ABSTRACT);

        assertEquals(0, result.comparedWith());
        assertTrue(result.matches().isEmpty());
        assertFalse(result.warning());
    }

    @Test
    void theCallersOwnGroupTopicIsLeftOut() {
        stored.add(topic(10L, Track.THESIS, TITLE, ABSTRACT));

        SimilarityResultView result = service.check(1L, TITLE, ABSTRACT);

        assertEquals(0, result.comparedWith());
        assertTrue(result.matches().isEmpty());
    }

    @Test
    void supervisorTopicPostsAreComparedToo() {
        TopicPost post = new TopicPost(person(30L, Role.SUPERVISOR), Track.PROJECT, SEMESTER, TITLE, ABSTRACT, null, 1,
                LocalDate.of(2027, 1, 31));
        when(posts.findAll()).thenReturn(List.of(post));

        SimilarityResultView result = service.check(1L, TITLE, ABSTRACT);

        assertEquals(1, result.matches().size());
        assertEquals("TOPIC_POST", result.matches().get(0).source());
        assertEquals(Track.PROJECT, result.matches().get(0).track());
        assertTrue(result.warning());
    }

    @Test
    void onlyTheFiveBestMatchesAreReturned() {
        for (long i = 0; i < 7; i++) {
            stored.add(topic(40L + i, Track.THESIS, TITLE, ABSTRACT));
        }

        SimilarityResultView result = service.check(1L, TITLE, ABSTRACT);

        assertEquals(7, result.comparedWith());
        assertEquals(TopicSimilarityService.MAX_MATCHES, result.matches().size());
    }

    @Test
    void matchesAreSortedFromMostToLeastSimilar() {
        stored.add(topic(20L, Track.THESIS, "Phishing email filter", "A small filter for phishing emails in mailboxes."));
        stored.add(topic(21L, Track.THESIS, TITLE, ABSTRACT));

        SimilarityResultView result = service.check(1L, TITLE, ABSTRACT);

        assertEquals(2, result.matches().size());
        assertTrue(result.matches().get(0).scorePercent() >= result.matches().get(1).scorePercent());
        assertEquals(TITLE, result.matches().get(0).title());
    }

    @Test
    void longExcerptsAreCut() {
        stored.add(topic(20L, Track.THESIS, TITLE, ABSTRACT + " " + "More phishing email detail. ".repeat(20)));

        SimilarityResultView result = service.check(1L, TITLE, ABSTRACT);

        assertTrue(result.matches().get(0).excerpt().endsWith("..."));
        assertTrue(result.matches().get(0).excerpt().length() <= 163);
    }

    @Test
    void onlyStudentsMayCheck() {
        AppUser supervisor = person(2L, Role.SUPERVISOR);
        when(users.findById(2L)).thenReturn(Optional.of(supervisor));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.check(2L, TITLE, ABSTRACT));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
    }

    @Test
    void unknownUserIsNotLoggedIn() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.check(99L, TITLE, ABSTRACT));
        assertEquals(HttpStatus.UNAUTHORIZED, e.getStatusCode());
    }

    @Test
    void blankTitleAndShortAbstractAreRefused() {
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.check(1L, "   ", ABSTRACT)).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.check(1L, TITLE, "too short")).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, assertThrows(ResponseStatusException.class,
                () -> service.check(1L, "x".repeat(201), ABSTRACT)).getStatusCode());
    }

    @Test
    void checkSavesNothing() {
        service.check(1L, TITLE, ABSTRACT);

        verify(registered, never()).save(any());
    }

    // ---------- register ----------

    @Test
    void registerSavesANewTopicForTheCallersGroup() {
        TopicRegistrationResult result = service.register(1L, "  " + TITLE + "  ", ABSTRACT);

        assertEquals(TITLE, result.topic().title());
        assertEquals(10L, result.topic().groupId());
        assertFalse(result.similarity().warning());
        verify(registered).save(any(RegisteredTopic.class));
    }

    @Test
    void registerReplacesTheExistingTopicOfTheGroup() {
        RegisteredTopic existing = topic(10L, Track.THESIS, OTHER_TITLE, OTHER_ABSTRACT);
        when(registered.findByGroup_Id(10L)).thenReturn(Optional.of(existing));

        TopicRegistrationResult result = service.register(1L, TITLE, ABSTRACT);

        assertEquals(TITLE, existing.getTitle());
        assertEquals(ABSTRACT, existing.getAbstractText());
        assertEquals(TITLE, result.topic().title());
    }

    @Test
    void aSimilarTopicWarnsButDoesNotBlockRegistration() {
        stored.add(topic(20L, Track.THESIS, TITLE, ABSTRACT));

        TopicRegistrationResult result = service.register(1L, TITLE, ABSTRACT);

        assertTrue(result.similarity().warning());
        assertEquals(1, result.similarity().matches().size());
        verify(registered).save(any(RegisteredTopic.class));
    }

    @Test
    void registerNeedsAGroup() {
        when(members.findByMemberIdAndActiveTrue(1L)).thenReturn(Optional.empty());

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.register(1L, TITLE, ABSTRACT));
        assertEquals(HttpStatus.FORBIDDEN, e.getStatusCode());
        verify(registered, never()).save(any());
    }

    @Test
    void internshipGroupsCannotRegisterAResearchTopic() {
        StudentGroup internship = group(11L, Track.INTERNSHIP);
        when(members.findByMemberIdAndActiveTrue(1L)).thenReturn(Optional.of(new GroupMember(internship, student)));

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.register(1L, TITLE, ABSTRACT));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        verify(registered, never()).save(any());
    }

    @Test
    void disbandedGroupsCannotRegister() {
        group.disband();

        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.register(1L, TITLE, ABSTRACT));
        assertEquals(HttpStatus.BAD_REQUEST, e.getStatusCode());
        verify(registered, never()).save(any());
    }

    // ---------- mine and levels ----------

    @Test
    void mineIsNullWhenTheGroupHasNoTopic() {
        assertNull(service.mine(1L));
    }

    @Test
    void mineReturnsTheGroupTopic() {
        RegisteredTopic existing = topic(10L, Track.THESIS, TITLE, ABSTRACT);
        when(registered.findByGroup_Id(10L)).thenReturn(Optional.of(existing));

        RegisteredTopicView view = service.mine(1L);

        assertEquals(TITLE, view.title());
        assertEquals(10L, view.groupId());
    }

    @Test
    void levelsFollowTheThresholds() {
        assertEquals("HIGH", TopicSimilarityService.levelOf(60));
        assertEquals("HIGH", TopicSimilarityService.levelOf(100));
        assertEquals("MEDIUM", TopicSimilarityService.levelOf(59));
        assertEquals("MEDIUM", TopicSimilarityService.levelOf(35));
        assertEquals("LOW", TopicSimilarityService.levelOf(34));
        assertEquals("LOW", TopicSimilarityService.levelOf(5));
    }

    // ---------- helpers ----------

    private AppUser person(long id, Role role) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, role, "pw",
                role == Role.STUDENT ? "2000000" + id : null);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private StudentGroup group(long id, Track track) {
        StudentGroup g = new StudentGroup(track, SEMESTER, student);
        ReflectionTestUtils.setField(g, "id", id);
        return g;
    }

    private RegisteredTopic topic(long groupId, Track track, String title, String abstractText) {
        return new RegisteredTopic(group(groupId, track), title, abstractText, student);
    }
}
