package com.thesismate.dto;

import java.time.LocalDateTime;

import com.thesismate.model.ReportStatus;

/** F13: one entry of the decision log. */
public record DecisionView(Long id, Long versionId, ReportStatus fromStatus, ReportStatus toStatus,
                           String decidedByName, String reason, LocalDateTime decidedAt) {
}
