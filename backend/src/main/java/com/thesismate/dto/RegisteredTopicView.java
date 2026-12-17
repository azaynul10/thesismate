package com.thesismate.dto;

import java.time.LocalDateTime;

/** F14: the topic a group has registered. */
public record RegisteredTopicView(Long id, Long groupId, String title, String abstractText, LocalDateTime updatedAt) {
}
