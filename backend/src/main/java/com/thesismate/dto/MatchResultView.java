package com.thesismate.dto;

import java.util.List;

import com.thesismate.model.Track;

/** F3: the ranking for one group, plus the supervisors that were left out and why. */
public record MatchResultView(
        Long groupId,
        Track track,
        String semester,
        List<String> interests,
        String formula,
        List<SupervisorMatchView> ranked,
        List<Excluded> excluded) {

    public record Excluded(Long supervisorId, String fullName, String reason) {
    }
}
