package com.thesismate.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** F12: the supervisor opens a thread on a section of a report version, with the first comment. */
public record ReviewThreadRequest(
        @NotBlank(message = "Section is required") @Size(max = 150, message = "At most 150 characters") String sectionLabel,
        @Min(value = 1, message = "Page must be 1 or more") Integer pageNumber,
        @NotBlank(message = "Comment is required") @Size(max = 4000, message = "At most 4000 characters") String body) {
}
