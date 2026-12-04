package com.thesismate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** F12: a reply in a review thread. */
public record ReviewMessageRequest(
        @NotBlank(message = "Comment is required") @Size(max = 4000, message = "At most 4000 characters") String body) {
}
