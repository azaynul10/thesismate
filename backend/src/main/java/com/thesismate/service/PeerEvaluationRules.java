package com.thesismate.service;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.thesismate.dto.PeerEvaluationDtos.StudentResult;
import com.thesismate.model.AppUser;
import com.thesismate.model.PeerRating;

/**
 * F9 rules, free of database code so they are easy to test.
 * <ul>
 *   <li>Peer rating needs a group of at least two members.</li>
 *   <li>A milestone is open for rating when all its tasks are done or its due date has arrived.</li>
 *   <li>A student's result is hidden until enough teammates have rated them: two, or every teammate in a group
 *       of two, so a single rating can never be traced back to its author.</li>
 *   <li>A student is flagged as a low contributor when the average of everything visible is below 2.5.</li>
 * </ul>
 */
public final class PeerEvaluationRules {

    public static final int MIN_GROUP_SIZE = 2;
    public static final int PRIVACY_MIN_RATERS = 2;
    public static final double LOW_AVERAGE = 2.5;

    private PeerEvaluationRules() {
    }

    public static boolean groupCanRate(int activeMembers) {
        return activeMembers >= MIN_GROUP_SIZE;
    }

    /** How many different teammates must have rated a student before the result is shown. */
    public static int requiredRaters(int activeMembers) {
        return Math.max(1, Math.min(PRIVACY_MIN_RATERS, activeMembers - 1));
    }

    public static boolean milestoneOpen(boolean completed, LocalDate dueDate, LocalDate today) {
        return completed || (dueDate != null && !dueDate.isAfter(today));
    }

    public static boolean flagged(double average) {
        return average < LOW_AVERAGE;
    }

    public static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    /** Turns the ratings one student received into a result, hiding it when too few teammates rated. */
    public static StudentResult resultFor(AppUser student, List<PeerRating> received, int required) {
        Set<Long> raters = new HashSet<>();
        for (PeerRating r : received) {
            raters.add(r.getRater().getId());
        }
        if (raters.size() < required || received.isEmpty()) {
            return new StudentResult(student.getId(), student.getFullName(), student.getStudentId(),
                    raters.size(), true, null, null, null, null, null, false);
        }
        double average = received.stream().mapToDouble(PeerRating::average).average().orElse(0);
        double contribution = received.stream().mapToInt(PeerRating::getContribution).average().orElse(0);
        double reliability = received.stream().mapToInt(PeerRating::getReliability).average().orElse(0);
        double communication = received.stream().mapToInt(PeerRating::getCommunication).average().orElse(0);
        double quality = received.stream().mapToInt(PeerRating::getQuality).average().orElse(0);
        return new StudentResult(student.getId(), student.getFullName(), student.getStudentId(), raters.size(),
                false, round2(average), round2(contribution), round2(reliability), round2(communication),
                round2(quality), flagged(average));
    }
}
