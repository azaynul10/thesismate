package com.thesismate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** F23: the GitHub username of the logged-in member. */
public record GithubLoginRequest(
        @NotBlank(message = "GitHub username is required") @Size(max = 39, message = "At most 39 characters") String githubLogin) {
}
