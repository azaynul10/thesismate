package com.thesismate.dto;

import com.thesismate.model.ReportStatus;

/** F13: the new status, the reason, and the version the decider looked at. */
public record DecisionRequest(ReportStatus decision, String reason, Long versionId) {
}
