package com.thesismate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateChangeRequest(
        @NotNull(message = "Choose the supervisor you want to replace") Long allocationId,
        @NotNull(message = "Choose the new supervisor") Long newSupervisorId,
        @NotBlank(message = "A reason is required")
        @Size(max = 1000, message = "Reason must be at most 1000 characters") String reason) {
}