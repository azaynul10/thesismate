package com.thesismate.dto;

import com.thesismate.model.Phase;
import com.thesismate.model.ReportStatus;
import com.thesismate.model.Track;

/** F13: one report waiting for a decision (supervisor queue: SUBMITTED, committee queue: SUPERVISOR_APPROVED). */
public record ApprovalItemView(Long reportId, Long groupId, Track track, String semester, Phase phase,
                               ReportStatus status, Long latestVersionId, Integer latestVersionNo) {
}
