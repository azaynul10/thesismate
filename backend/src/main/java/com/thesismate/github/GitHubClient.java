package com.thesismate.github;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * F23: the few questions ThesisMate asks GitHub. The real implementation is RestGitHubClient (GitHub REST API);
 * the tests replace it with a fake so that no test needs the internet.
 * Every method throws GitHubException when GitHub cannot be reached or refuses the request (for example rate limit).
 */
public interface GitHubClient {

    record RepoInfo(String owner, String name, String defaultBranch) {
    }

    record TagInfo(String name, String commitSha) {
    }

    /** Commits of one GitHub user (login) up to a given commit. */
    record AuthorCommits(String login, int count, LocalDateTime lastCommitAt) {
    }

    /** Empty when the repository does not exist or is not public. */
    Optional<RepoInfo> findRepo(String owner, String name);

    /** Empty when the repository has no tag with this name. The commit is the one the tag points to. */
    Optional<TagInfo> findTag(String owner, String name, String tag);

    /** Number of commits per GitHub user, for all commits reachable from {@code commitSha}. */
    List<AuthorCommits> commitsUpTo(String owner, String name, String commitSha);
}
