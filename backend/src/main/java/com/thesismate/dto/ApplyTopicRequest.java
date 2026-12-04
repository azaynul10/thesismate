package com.thesismate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ApplyTopicRequest(
        @NotBlank(message = "Pitch is required")
        @Size(max = 2000, message = "Pitch must be at most 2000 characters") String pitch) {
}
