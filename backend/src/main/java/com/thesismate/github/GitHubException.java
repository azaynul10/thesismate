package com.thesismate.github;

/** F23: GitHub could not be reached or refused a request (network error, rate limit, server error). */
public class GitHubException extends RuntimeException {

    public GitHubException(String message) {
        super(message);
    }

    public GitHubException(String message, Throwable cause) {
        super(message, cause);
    }
}
