package com.thesismate.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.thesismate.model.ReviewThreadStatus;

/** A review thread with all its messages. */
public record ReviewThreadView(
        Long id,
        Long reportVersionId,
        String sectionLabel,
        Integer pageNumber,
        ReviewThreadStatus status,
        String createdByName,
        LocalDateTime createdAt,
        String closedByName,
        LocalDateTime closedAt,
        List<ReviewMessageView> messages) {
}
