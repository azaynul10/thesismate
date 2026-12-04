package com.thesismate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** F23: the GitHub repository of the group, for example https://github.com/owner/repo. */
public record LinkRepositoryRequest(
        @NotBlank(message = "Repository URL is required") @Size(max = 300, message = "At most 300 characters") String repoUrl) {
}
