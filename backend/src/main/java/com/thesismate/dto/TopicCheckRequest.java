package com.thesismate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** F14: a research title and abstract to compare, or to register for the group. */
public record TopicCheckRequest(
        @NotBlank(message = "Title is required")
        @Size(max = 200, message = "Title must be at most 200 characters") String title,
        @NotBlank(message = "Abstract is required")
        @Size(max = 3000, message = "Abstract must be at most 3000 characters") String abstractText) {
}
