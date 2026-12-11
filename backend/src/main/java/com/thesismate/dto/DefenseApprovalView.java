package com.thesismate.dto;

import java.time.LocalDateTime;

import com.thesismate.model.Track;

/** F13: one group on a supervisor's final defense list. */
public record DefenseApprovalView(Long id, Long groupId, Track track, String semester, String supervisorName,
                                  LocalDateTime submittedAt) {
}
