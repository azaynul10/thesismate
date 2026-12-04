package com.thesismate.service;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.CommitSummaryView;
import com.thesismate.dto.GithubAccountView;
import com.thesismate.dto.PhaseReleaseView;
import com.thesismate.dto.ProjectReleaseView;
import com.thesismate.dto.ProjectRepositoryView;
import com.thesismate.dto.ReleaseOverviewView;
import com.thesismate.dto.ReleaseRequest;
import com.thesismate.github.GitHubClient;
import com.thesismate.github.GitHubClient.AuthorCommits;
import com.thesismate.github.GitHubClient.RepoInfo;
import com.thesismate.github.GitHubClient.TagInfo;
import com.thesismate.github.GitHubException;
import com.thesismate.model.AppUser;
import com.thesismate.model.MemberGithubAccount;
import com.thesismate.model.Phase;
import com.thesismate.model.ProjectGithubRepo;
import com.thesismate.model.ProjectRelease;
import com.thesismate.model.ReleaseCommitSummary;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.Track;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.MemberGithubAccountRepository;
import com.thesismate.repository.ProjectGithubRepoRepository;
import com.thesismate.repository.ProjectReleaseRepository;
import com.thesismate.repository.ReleaseCommitSummaryRepository;
import com.thesismate.service.GroupAccessService.Access;
import com.thesismate.service.GroupAccessService.Viewer;
import com.thesismate.service.SubmissionWindowService.SubmissionCheck;

/**
 * F23: project prototype release and repository tracking (PROJECT track only).
 * A member links the group's GitHub repository (checked through the GitHub REST API) and gives their GitHub username.
 * Each phase gets one release tied to a Git tag; the commit counts per author up to that tag are saved as evidence.
 * A release can be published or edited until the phase deadline (submission window plus the group's extension).
 */
@Service
public class ReleaseService {

    private static final Pattern REPO_URL = Pattern.compile(
            "^https://github\\.com/([A-Za-z0-9](?:[A-Za-z0-9-]{0,38}))/([A-Za-z0-9._-]{1,100}?)(?:\\.git)?/?$");
    private static final Pattern LOGIN = Pattern.compile("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$");
    private static final Pattern TAG = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._/-]{0,99}$");

    /** Owner and name of a GitHub repository, read from its URL. */
    record RepoRef(String owner, String name) {
    }

    private final GroupAccessService access;
    private final SubmissionWindowService windows;
    private final GroupMemberRepository members;
    private final ProjectGithubRepoRepository repos;
    private final MemberGithubAccountRepository accounts;
    private final ProjectReleaseRepository releases;
    private final ReleaseCommitSummaryRepository summaries;
    private final GitHubClient github;

    public ReleaseService(GroupAccessService access, SubmissionWindowService windows, GroupMemberRepository members,
                          ProjectGithubRepoRepository repos, MemberGithubAccountRepository accounts,
                          ProjectReleaseRepository releases, ReleaseCommitSummaryRepository summaries,
                          GitHubClient github) {
        this.access = access;
        this.windows = windows;
        this.members = members;
        this.repos = repos;
        this.accounts = accounts;
        this.releases = releases;
        this.summaries = summaries;
        this.github = github;
    }

    // ---------- read ----------

    /** Members, the allocated supervisor and the coordinator may read. */
    @Transactional(readOnly = true)
    public ReleaseOverviewView overview(Long userId, Long groupId) {
        Access a = access.requireReadAccess(userId, groupId);
        requireProjectTrack(a.group());
        Optional<ProjectGithubRepo> repo = repos.findByGroup_Id(groupId);
        Map<Long, MemberGithubAccount> byUser = accounts.findByGroup_Id(groupId).stream()
                .collect(Collectors.toMap(m -> m.getUser().getId(), m -> m, (x, y) -> x));
        List<GithubAccountView> memberViews = members.findByGroupIdAndActiveTrue(groupId).stream()
                .map(m -> new GithubAccountView(m.getMember().getId(), m.getMember().getFullName(),
                        byUser.containsKey(m.getMember().getId()) ? byUser.get(m.getMember().getId()).getGithubLogin() : null))
                .toList();
        Map<Phase, ProjectRelease> byPhase = releases.findByGroup_Id(groupId).stream()
                .collect(Collectors.toMap(ProjectRelease::getPhase, r -> r, (x, y) -> x));
        LocalDateTime now = LocalDateTime.now();
        boolean canWrite = a.viewer() == Viewer.MEMBER && a.group().getStatus() == StudentGroup.Status.ACTIVE;
        List<PhaseReleaseView> phases = java.util.Arrays.stream(Phase.values()).map(phase -> {
            ProjectRelease release = byPhase.get(phase);
            String note;
            boolean can = false;
            if (repo.isEmpty()) {
                note = "Link the GitHub repository first";
            } else {
                SubmissionCheck check = windows.checkSubmission(groupId, phase, now);
                if (!check.allowed()) {
                    note = release != null ? "Locked: " + check.reason() : check.reason();
                } else if (check.late()) {
                    note = "The deadline has passed. The release is locked.";
                } else {
                    note = release == null ? "Open until the deadline" : "You can edit until the deadline";
                    can = canWrite;
                }
            }
            return new PhaseReleaseView(phase, can, note, release == null ? null : toView(release));
        }).toList();
        return new ReleaseOverviewView(repo.map(this::toView).orElse(null), memberViews, phases);
    }

    // ---------- repository and GitHub username ----------

    /** Any active member links the repository. It can be replaced only while no release has been published. */
    @Transactional
    public ProjectRepositoryView linkRepository(Long userId, Long groupId, String repoUrl) {
        Access a = access.requireMember(userId, groupId);
        access.requireActive(a.group());
        requireProjectTrack(a.group());
        RepoRef ref = parseRepoUrl(repoUrl);
        Optional<ProjectGithubRepo> existing = repos.findByGroup_Id(groupId);
        if (existing.isPresent() && releases.existsByGroup_Id(groupId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A release was already published, so the repository can no longer be changed");
        }
        RepoInfo info = callGitHub(() -> github.findRepo(ref.owner(), ref.name()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "GitHub repository not found. It must exist and be public."));
        String url = "https://github.com/" + info.owner() + "/" + info.name();
        LocalDateTime now = LocalDateTime.now();
        ProjectGithubRepo saved;
        if (existing.isPresent()) {
            existing.get().relink(url, info.owner(), info.name(), info.defaultBranch(), a.user(), now);
            saved = repos.save(existing.get());
        } else {
            saved = repos.save(new ProjectGithubRepo(a.group(), url, info.owner(), info.name(),
                    info.defaultBranch(), a.user(), now));
        }
        return toView(saved);
    }

    /** A member sets or changes their own GitHub username, so commits can be matched to them. */
    @Transactional
    public GithubAccountView saveGithubLogin(Long userId, Long groupId, String githubLogin) {
        Access a = access.requireMember(userId, groupId);
        access.requireActive(a.group());
        requireProjectTrack(a.group());
        String login = githubLogin == null ? "" : githubLogin.trim();
        if (!LOGIN.matcher(login).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter a valid GitHub username (letters, digits and single hyphens, up to 39 characters)");
        }
        Optional<MemberGithubAccount> sameLogin = accounts.findByGroup_IdAndGithubLoginIgnoreCase(groupId, login);
        if (sameLogin.isPresent() && !sameLogin.get().getUser().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Another member of this group already uses this GitHub username");
        }
        MemberGithubAccount account = accounts.findByGroup_IdAndUser_Id(groupId, userId)
                .map(existing -> {
                    existing.changeLogin(login);
                    return existing;
                })
                .orElseGet(() -> new MemberGithubAccount(a.group(), a.user(), login));
        accounts.save(account);
        return new GithubAccountView(userId, a.user().getFullName(), login);
    }

    // ---------- releases ----------

    /** Publishes the release of a phase, or edits it, until the phase deadline. */
    @Transactional
    public ProjectReleaseView publish(Long userId, Long groupId, Phase phase, ReleaseRequest request) {
        Access a = access.requireMember(userId, groupId);
        access.requireActive(a.group());
        requireProjectTrack(a.group());
        if (phase == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Phase is required");
        }
        ProjectGithubRepo repo = repos.findByGroup_Id(groupId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Link the GitHub repository first"));
        SubmissionCheck check = windows.checkSubmission(groupId, phase, LocalDateTime.now());
        if (!check.allowed()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, check.reason());
        }
        if (check.late()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The deadline for this phase has passed. The release is locked.");
        }

        String tag = request.tagName() == null ? "" : request.tagName().trim();
        String title = request.title() == null ? "" : request.title().trim();
        String notes = request.releaseNotes() == null ? "" : request.releaseNotes().trim();
        String demo = request.demoVideoUrl() == null ? "" : request.demoVideoUrl().trim();
        if (!TAG.matcher(tag).matches() || tag.contains("..") || tag.endsWith("/") || tag.endsWith(".lock")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid Git tag name, for example v1.0");
        }
        if (title.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
        }
        if (notes.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Release notes are required");
        }
        requireWebLink(demo);

        TagInfo tagInfo = callGitHub(() -> github.findTag(repo.getOwnerName(), repo.getRepoName(), tag))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Tag '" + tag + "' was not found in the repository. Push the tag to GitHub first."));

        Optional<ProjectRelease> existing = releases.findByGroup_Id(groupId).stream()
                .filter(r -> r.getPhase() == phase).findFirst();
        Optional<ProjectRelease> tagOwner = releases.findByRepository_IdAndTagName(repo.getId(), tag);
        if (tagOwner.isPresent() && (existing.isEmpty() || !tagOwner.get().getId().equals(existing.get().getId()))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This tag is already used for another phase");
        }

        List<AuthorCommits> commits = callGitHub(() ->
                github.commitsUpTo(repo.getOwnerName(), repo.getRepoName(), tagInfo.commitSha()));

        ProjectRelease release;
        if (existing.isPresent()) {
            release = existing.get();
            release.update(tag, tagInfo.commitSha(), title, notes, demo);
            release = releases.save(release);
            summaries.deleteByReleaseId(release.getId());
        } else {
            release = releases.save(new ProjectRelease(a.group(), repo, phase, tag, tagInfo.commitSha(),
                    title, notes, demo, a.user()));
        }
        for (AuthorCommits c : commits) {
            AppUser member = accounts.findByGroup_IdAndGithubLoginIgnoreCase(groupId, c.login())
                    .map(MemberGithubAccount::getUser).orElse(null);
            summaries.save(new ReleaseCommitSummary(release, c.login(), member, c.count(), c.lastCommitAt()));
        }
        return toView(release);
    }

    // ---------- helpers ----------

    /** Reads owner and name from https://github.com/owner/repo (a trailing .git or slash is allowed). */
    static RepoRef parseRepoUrl(String url) {
        Matcher m = REPO_URL.matcher(url == null ? "" : url.trim());
        if (!m.matches() || m.group(2).equals(".") || m.group(2).equals("..")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enter the repository link like https://github.com/owner/repository");
        }
        return new RepoRef(m.group(1), m.group(2));
    }

    private void requireProjectTrack(StudentGroup group) {
        if (group.getTrack() != Track.PROJECT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Releases are only for Project track groups");
        }
    }

    private void requireWebLink(String link) {
        try {
            URI uri = URI.create(link);
            String scheme = uri.getScheme();
            if (uri.getHost() != null && ("http".equals(scheme) || "https".equals(scheme))) {
                return;
            }
        } catch (IllegalArgumentException ignored) {
            // falls through to the error below
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The demo video link must start with http:// or https://");
    }

    private <T> T callGitHub(Supplier<T> call) {
        try {
            return call.get();
        } catch (GitHubException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, e.getMessage());
        }
    }

    private ProjectRepositoryView toView(ProjectGithubRepo r) {
        return new ProjectRepositoryView(r.getRepoUrl(), r.getOwnerName(), r.getRepoName(), r.getDefaultBranch(),
                r.getLinkedBy().getFullName(), r.getVerifiedAt());
    }

    private ProjectReleaseView toView(ProjectRelease r) {
        List<CommitSummaryView> commits = summaries.findByRelease_IdOrderByCommitCountDesc(r.getId()).stream()
                .map(s -> new CommitSummaryView(s.getGithubLogin(),
                        s.getUser() == null ? null : s.getUser().getFullName(), s.getCommitCount(), s.getLastCommitAt()))
                .toList();
        return new ProjectReleaseView(r.getId(), r.getPhase(), r.getTagName(), r.getTagCommitSha(),
                r.getRepository().getRepoUrl() + "/tree/" + r.getTagName(), r.getTitle(), r.getReleaseNotes(),
                r.getDemoVideoUrl(), r.getPublishedBy().getFullName(), r.getPublishedAt(), commits);
    }
}
