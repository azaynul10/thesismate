package com.thesismate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** F23: publish or edit the release of one phase. The tag must exist in the linked repository. */
public record ReleaseRequest(
        @NotBlank(message = "Tag is required") @Size(max = 100, message = "At most 100 characters") String tagName,
        @NotBlank(message = "Title is required") @Size(max = 150, message = "At most 150 characters") String title,
        @NotBlank(message = "Release notes are required") @Size(max = 10000, message = "At most 10000 characters") String releaseNotes,
        @NotBlank(message = "Demo video link is required") @Size(max = 500, message = "At most 500 characters") String demoVideoUrl) {
}
