package com.thesismate.dto;

import java.time.LocalDate;
import java.util.List;

import com.thesismate.model.Track;

/**
 * F5 card. status is the effective state: OPEN, FILLED, CLOSED, or EXPIRED once the deadline passed.
 * applyBlockers is only filled for students: empty list = the student's group can apply.
 */
public record TopicPostView(
        Long id,
        Long supervisorId,
        String supervisorName,
        Track track,
        String semester,
        String title,
        String problemStatement,
        String prerequisites,
        int positions,
        long acceptedGroups,
        long remainingPositions,
        long pendingApplications,
        LocalDate deadline,
        String status,
        List<String> applyBlockers) {
}
