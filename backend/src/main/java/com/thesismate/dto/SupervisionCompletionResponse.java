package com.thesismate.dto;

/** F7: result of completing a group's supervision. */
public record SupervisionCompletionResponse(Long groupId, int completedAllocations) {
}