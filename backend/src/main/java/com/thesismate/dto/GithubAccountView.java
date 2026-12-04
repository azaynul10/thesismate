package com.thesismate.dto;

/** F23: a group member and the GitHub username they gave (empty until they set it). */
public record GithubAccountView(Long userId, String fullName, String githubLogin) {
}
