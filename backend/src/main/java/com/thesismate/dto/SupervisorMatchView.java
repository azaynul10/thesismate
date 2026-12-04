package com.thesismate.dto;

import java.util.List;

/** F3: one ranked supervisor with the full score breakdown, so the student can see why. */
public record SupervisorMatchView(
        int rank,
        Long supervisorId,
        Long profileId,
        String fullName,
        String officeRoom,
        List<String> researchAreas,
        List<String> matchedInterests,
        int capacity,
        long remainingSlots,
        long pendingRequests,
        int score,
        List<ScorePart> breakdown) {

    /** value is 0..1, points = weight x value x 100. */
    public record ScorePart(String factor, double weight, double value, double points, String explanation) {
    }
}
