package com.thesismate.dto;

import java.time.LocalDateTime;

import com.thesismate.model.Role;

/** One message of a review thread, with who wrote it. */
public record ReviewMessageView(Long id, String authorName, Role authorRole, String body, LocalDateTime createdAt) {
}
