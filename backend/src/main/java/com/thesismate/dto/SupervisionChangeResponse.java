package com.thesismate.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.thesismate.model.SupervisorRole;
import com.thesismate.model.Track;

public record SupervisionChangeResponse(
        Long id,
        Long groupId,
        Track track,
        String semester,
        Long allocationId,
        Long currentSupervisorId,
        String currentSupervisorName,
        Long newSupervisorId,
        String newSupervisorName,
        SupervisorRole role,
        String reason,
        String status,
        String supervisorResponseReason,
        String coordinatorDecisionReason,
        List<String> groupMembers,
        LocalDateTime createdAt,
        LocalDateTime supervisorRespondedAt,
        LocalDateTime closedAt) {
}