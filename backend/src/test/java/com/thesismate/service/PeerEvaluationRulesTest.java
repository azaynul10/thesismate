package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.thesismate.dto.PeerEvaluationDtos.StudentResult;
import com.thesismate.model.AppUser;
import com.thesismate.model.Milestone;
import com.thesismate.model.PeerRating;
import com.thesismate.model.Phase;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.Track;

class PeerEvaluationRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 18);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 18, 10, 0);

    private static AppUser person(long id) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, Role.STUDENT, "pw", "2000000" + id);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    private static PeerRating rating(AppUser rater, AppUser ratee, int a, int b, int c, int d) {
        StudentGroup g = new StudentGroup(Track.THESIS, "Fall 2026", rater);
        Milestone m = new Milestone(g, "M1", null, Phase.PRE_THESIS_1, TODAY, 1, false, null, rater);
        return new PeerRating(m, rater, ratee, a, b, c, d, NOW);
    }

    @Test
    void aGroupNeedsAtLeastTwoMembers() {
        assertFalse(PeerEvaluationRules.groupCanRate(1));
        assertTrue(PeerEvaluationRules.groupCanRate(2));
    }

    @Test
    void privacyMinimumIsTwoRatersOrEveryTeammateInAGroupOfTwo() {
        assertEquals(1, PeerEvaluationRules.requiredRaters(2));
        assertEquals(2, PeerEvaluationRules.requiredRaters(3));
        assertEquals(2, PeerEvaluationRules.requiredRaters(5));
    }

    @Test
    void aMilestoneOpensWhenCompletedOrDueDateArrives() {
        assertTrue(PeerEvaluationRules.milestoneOpen(true, TODAY.plusDays(30), TODAY));
        assertTrue(PeerEvaluationRules.milestoneOpen(false, TODAY, TODAY));
        assertTrue(PeerEvaluationRules.milestoneOpen(false, TODAY.minusDays(1), TODAY));
        assertFalse(PeerEvaluationRules.milestoneOpen(false, TODAY.plusDays(1), TODAY));
        assertFalse(PeerEvaluationRules.milestoneOpen(false, null, TODAY));
    }

    @Test
    void lowContributorIsBelowTwoPointFive() {
        assertTrue(PeerEvaluationRules.flagged(2.49));
        assertFalse(PeerEvaluationRules.flagged(2.5));
    }

    @Test
    void ratingsAverageTheFourCriteria() {
        assertEquals(3.5, rating(person(1), person(2), 5, 4, 3, 2).average());
    }

    @Test
    void aRatingCannotBeForYourselfOrOutOfRange() {
        AppUser a = person(1);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> rating(a, a, 3, 3, 3, 3));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> rating(person(1), person(2), 0, 3, 3, 3));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> rating(person(1), person(2), 3, 3, 6, 3));
    }

    @Test
    void resultIsHiddenUntilEnoughTeammatesHaveRated() {
        AppUser target = person(1);
        StudentResult one = PeerEvaluationRules.resultFor(target,
                List.of(rating(person(2), target, 5, 5, 5, 5)), 2);
        assertTrue(one.hidden());
        assertNull(one.average());
        assertFalse(one.flagged());
        assertEquals(1, one.raters());
    }

    @Test
    void resultAveragesWhenEnoughTeammatesHaveRated() {
        AppUser target = person(1);
        StudentResult r = PeerEvaluationRules.resultFor(target, List.of(
                rating(person(2), target, 4, 4, 4, 4),
                rating(person(3), target, 2, 3, 2, 3)), 2);
        assertFalse(r.hidden());
        assertEquals(3.25, r.average());
        assertEquals(3.0, r.contribution());
        assertEquals(3.5, r.reliability());
        assertEquals(2, r.raters());
        assertFalse(r.flagged());
    }

    @Test
    void lowAverageIsFlagged() {
        AppUser target = person(1);
        StudentResult r = PeerEvaluationRules.resultFor(target, List.of(
                rating(person(2), target, 2, 2, 2, 2),
                rating(person(3), target, 3, 2, 2, 3)), 2);
        assertEquals(2.25, r.average());
        assertTrue(r.flagged());
    }

    @Test
    void noRatingsMeansHidden() {
        StudentResult r = PeerEvaluationRules.resultFor(person(1), List.of(), 1);
        assertTrue(r.hidden());
        assertEquals(0, r.raters());
    }
}
