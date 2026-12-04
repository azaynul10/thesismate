package com.thesismate.dto;

import java.time.LocalDate;

import com.thesismate.model.Track;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TopicPostRequest(
        @NotNull(message = "Track is required") Track track,
        @NotBlank(message = "Semester is required")
        @Size(max = 30, message = "Semester must be at most 30 characters") String semester,
        @NotBlank(message = "Title is required")
        @Size(max = 200, message = "Title must be at most 200 characters") String title,
        @NotBlank(message = "Problem statement is required")
        @Size(max = 4000, message = "Problem statement must be at most 4000 characters") String problemStatement,
        @Size(max = 2000, message = "Prerequisites must be at most 2000 characters") String prerequisites,
        @Min(value = 1, message = "At least 1 position") @Max(value = 10, message = "At most 10 positions") int positions,
        @NotNull(message = "Deadline is required") LocalDate deadline) {
}
