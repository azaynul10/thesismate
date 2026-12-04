package com.thesismate.dto;

import com.thesismate.model.SupervisorRole;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** F21: the Chairperson picks the internal faculty member who will supervise the intern. */
public record ApprovePlacementRequest(
        @NotNull(message = "Choose an internal supervisor") Long supervisorId,
        @NotNull(message = "Choose supervisor or co-supervisor") SupervisorRole role,
        @Size(max = 500, message = "Note must be at most 500 characters") String reason) {
}
