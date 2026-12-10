package com.thesismate.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.thesismate.model.SupervisorRole;

public record PlacementView(
        Long id,
        Long studentId,
        String studentName,
        String studentNumber,
        Long groupId,
        String semester,
        CompanyView company,
        String jobRole,
        LocalDate startDate,
        LocalDate endDate,
        String industrySupervisorName,
        String industrySupervisorTitle,
        String industrySupervisorEmail,
        String industrySupervisorPhone,
        String status,
        String decisionReason,
        String decidedByName,
        LocalDateTime decidedAt,
        Long internalSupervisorId,
        String internalSupervisorName,
        SupervisorRole internalRole,
        LocalDateTime createdAt,
        List<LogEntry> log) {

    public record LogEntry(String action, String reason, String actorName, LocalDateTime at) {
    }
}
