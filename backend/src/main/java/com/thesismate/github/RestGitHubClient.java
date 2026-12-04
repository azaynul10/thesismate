package com.thesismate.github;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * F23: talks to the GitHub REST API (https://api.github.com) with the JDK HttpClient.
 * Public repositories need no token. An optional token (environment variable GITHUB_TOKEN) only raises the rate limit;
 * it is never stored in the database or logged.
 */
@Component
public class RestGitHubClient implements GitHubClient {

    private static final String API = "https://api.github.com";
    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 10; // at most 1000 commits are counted

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ObjectMapper mapper = new ObjectMapper();
    private final String token;

    public RestGitHubClient(@Value("${thesismate.github.token:}") String token) {
        this.token = token == null ? "" : token.trim();
    }

    @Override
    public Optional<RepoInfo> findRepo(String owner, String name) {
        Optional<JsonNode> body = get("/repos/" + enc(owner) + "/" + enc(name));
        return body.map(n -> new RepoInfo(n.path("owner").path("login").asText(owner),
                n.path("name").asText(name), n.path("default_branch").asText("main")));
    }

    @Override
    public Optional<TagInfo> findTag(String owner, String name, String tag) {
        Optional<JsonNode> ref = get("/repos/" + enc(owner) + "/" + enc(name) + "/git/ref/tags/" + encPath(tag));
        if (ref.isEmpty()) {
            return Optional.empty();
        }
        String type = ref.get().path("object").path("type").asText();
        String sha = ref.get().path("object").path("sha").asText();
        // An annotated tag points to a tag object, which points to the commit.
        for (int i = 0; i < 3 && "tag".equals(type); i++) {
            Optional<JsonNode> tagObject = get("/repos/" + enc(owner) + "/" + enc(name) + "/git/tags/" + enc(sha));
            if (tagObject.isEmpty()) {
                return Optional.empty();
            }
            type = tagObject.get().path("object").path("type").asText();
            sha = tagObject.get().path("object").path("sha").asText();
        }
        if (!"commit".equals(type) || sha.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(new TagInfo(tag, sha));
    }

    @Override
    public List<AuthorCommits> commitsUpTo(String owner, String name, String commitSha) {
        Map<String, int[]> counts = new LinkedHashMap<>();
        Map<String, OffsetDateTime> latest = new LinkedHashMap<>();
        for (int page = 1; page <= MAX_PAGES; page++) {
            Optional<JsonNode> body = get("/repos/" + enc(owner) + "/" + enc(name) + "/commits?sha=" + enc(commitSha)
                    + "&per_page=" + PAGE_SIZE + "&page=" + page);
            if (body.isEmpty() || !body.get().isArray()) {
                break;
            }
            for (JsonNode commit : body.get()) {
                JsonNode author = commit.path("author");
                // Commits whose e-mail is not linked to a GitHub account have no login and are skipped.
                if (author.isMissingNode() || author.isNull() || author.path("login").asText("").isBlank()) {
                    continue;
                }
                String login = author.path("login").asText();
                counts.computeIfAbsent(login, k -> new int[1])[0]++;
                String date = commit.path("commit").path("author").path("date").asText("");
                if (!date.isBlank()) {
                    OffsetDateTime when = OffsetDateTime.parse(date);
                    latest.merge(login, when, (a, b) -> a.isAfter(b) ? a : b);
                }
            }
            if (body.get().size() < PAGE_SIZE) {
                break;
            }
        }
        List<AuthorCommits> result = new ArrayList<>();
        counts.forEach((login, c) -> {
            OffsetDateTime when = latest.get(login);
            result.add(new AuthorCommits(login, c[0],
                    when == null ? null : when.atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()));
        });
        return result;
    }

    /** GET on the GitHub API. 404 gives empty; any other problem is a GitHubException. */
    private Optional<JsonNode> get(String path) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(API + path))
                .timeout(Duration.ofSeconds(15))
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "thesismate")
                .GET();
        if (!token.isEmpty()) {
            request.header("Authorization", "Bearer " + token);
        }
        try {
            HttpResponse<String> response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 404 || status == 409) { // 409: an empty repository has no commits
                return Optional.empty();
            }
            if (status == 403 || status == 429) {
                throw new GitHubException("GitHub refused the request (rate limit). Try again in a few minutes.");
            }
            if (status < 200 || status >= 300) {
                throw new GitHubException("GitHub answered with status " + status);
            }
            return Optional.of(mapper.readTree(response.body()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GitHubException("The request to GitHub was interrupted", e);
        } catch (IOException e) {
            throw new GitHubException("GitHub could not be reached", e);
        }
    }

    private static String enc(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    /** Encodes each part of a tag name such as release/v1 but keeps the slashes. */
    private static String encPath(String value) {
        List<String> parts = new ArrayList<>();
        for (String part : value.split("/")) {
            parts.add(enc(part));
        }
        return String.join("/", parts);
    }
}
