package com.thesismate.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.GithubAccountView;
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

/** F23: rules of the release service. GitHub, the database and the submission windows are replaced by mocks. */
class ReleaseServiceTest {

    private static final Long USER = 5L;
    private static final Long GROUP = 3L;

    private GroupAccessService access;
    private SubmissionWindowService windows;
    private GroupMemberRepository members;
    private ProjectGithubRepoRepository repos;
    private MemberGithubAccountRepository accounts;
    private ProjectReleaseRepository releases;
    private ReleaseCommitSummaryRepository summaries;
    private GitHubClient github;
    private ReleaseService service;

    private StudentGroup group;
    private AppUser student;
    private ProjectGithubRepo repo;

    @BeforeEach
    void setUp() {
        access = mock(GroupAccessService.class);
        windows = mock(SubmissionWindowService.class);
        members = mock(GroupMemberRepository.class);
        repos = mock(ProjectGithubRepoRepository.class);
        accounts = mock(MemberGithubAccountRepository.class);
        releases = mock(ProjectReleaseRepository.class);
        summaries = mock(ReleaseCommitSummaryRepository.class);
        github = mock(GitHubClient.class);
        service = new ReleaseService(access, windows, members, repos, accounts, releases, summaries, github);

        group = mock(StudentGroup.class);
        when(group.getId()).thenReturn(GROUP);
        when(group.getTrack()).thenReturn(Track.PROJECT);
        when(group.getStatus()).thenReturn(StudentGroup.Status.ACTIVE);
        student = mock(AppUser.class);
        when(student.getId()).thenReturn(USER);
        when(student.getFullName()).thenReturn("Stu Dent");
        when(access.requireMember(USER, GROUP)).thenReturn(new Access(student, group, Viewer.MEMBER));
        repo = new ProjectGithubRepo(group, "https://github.com/own/repo", "own", "repo", "main", student,
                LocalDateTime.now());

        when(repos.save(any(ProjectGithubRepo.class))).thenAnswer(i -> i.getArgument(0));
        when(releases.save(any(ProjectRelease.class))).thenAnswer(i -> i.getArgument(0));
        when(summaries.save(any(ReleaseCommitSummary.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static ResponseStatusException fail(Runnable call) {
        return assertThrows(ResponseStatusException.class, call::run);
    }

    private static HttpStatus statusOf(ResponseStatusException e) {
        return HttpStatus.valueOf(e.getStatusCode().value());
    }

    private static ReleaseRequest request() {
        return new ReleaseRequest("v1.0", "First prototype", "Login and reports work.", "https://youtu.be/abc");
    }

    private void windowOpen() {
        when(windows.checkSubmission(eq(GROUP), any(), any())).thenReturn(new SubmissionCheck(true, false, "Window is open"));
    }

    private void repoLinked() {
        when(repos.findByGroup_Id(GROUP)).thenReturn(Optional.of(repo));
    }

    private void tagExists() {
        when(github.findTag("own", "repo", "v1.0")).thenReturn(Optional.of(new TagInfo("v1.0", "abc123")));
    }

    // ---------- URL parsing ----------

    @Test
    void parsesNormalRepositoryUrls() {
        assertEquals("own", ReleaseService.parseRepoUrl("https://github.com/own/repo").owner());
        assertEquals("repo", ReleaseService.parseRepoUrl("https://github.com/own/repo.git").name());
        assertEquals("repo", ReleaseService.parseRepoUrl("  https://github.com/own/repo/  ").name());
        assertEquals("my.repo_1", ReleaseService.parseRepoUrl("https://github.com/own/my.repo_1").name());
    }

    @Test
    void rejectsOtherUrls() {
        for (String bad : new String[] {"", "   ", "http://github.com/own/repo", "https://gitlab.com/own/repo",
                "https://github.com/own", "https://github.com/own/repo/tree/main", "https://github.com/-own/repo",
                "https://github.com/own/..", "github.com/own/repo"}) {
            assertEquals(HttpStatus.BAD_REQUEST, statusOf(fail(() -> ReleaseService.parseRepoUrl(bad))), bad);
        }
    }

    // ---------- linkRepository ----------

    @Test
    void linksNewRepositoryWithCanonicalUrl() {
        when(github.findRepo("Own", "Repo")).thenReturn(Optional.of(new RepoInfo("own", "repo", "develop")));
        ProjectRepositoryView view = service.linkRepository(USER, GROUP, "https://github.com/Own/Repo.git");
        assertEquals("https://github.com/own/repo", view.repoUrl());
        assertEquals("develop", view.defaultBranch());
        verify(repos).save(any(ProjectGithubRepo.class));
    }

    @Test
    void linkingUnknownRepositoryIsBadRequest() {
        when(github.findRepo("own", "repo")).thenReturn(Optional.empty());
        assertEquals(HttpStatus.BAD_REQUEST,
                statusOf(fail(() -> service.linkRepository(USER, GROUP, "https://github.com/own/repo"))));
        verify(repos, never()).save(any());
    }

    @Test
    void linkingWhenGitHubIsDownIsBadGateway() {
        when(github.findRepo("own", "repo")).thenThrow(new GitHubException("down"));
        assertEquals(HttpStatus.BAD_GATEWAY,
                statusOf(fail(() -> service.linkRepository(USER, GROUP, "https://github.com/own/repo"))));
    }

    @Test
    void repositoryCannotChangeAfterARelease() {
        repoLinked();
        when(releases.existsByGroup_Id(GROUP)).thenReturn(true);
        assertEquals(HttpStatus.CONFLICT,
                statusOf(fail(() -> service.linkRepository(USER, GROUP, "https://github.com/other/repo"))));
        verify(github, never()).findRepo(any(), any());
    }

    @Test
    void repositoryCanChangeBeforeAnyRelease() {
        repoLinked();
        when(releases.existsByGroup_Id(GROUP)).thenReturn(false);
        when(github.findRepo("other", "repo")).thenReturn(Optional.of(new RepoInfo("other", "repo", "main")));
        ProjectRepositoryView view = service.linkRepository(USER, GROUP, "https://github.com/other/repo");
        assertEquals("https://github.com/other/repo", view.repoUrl());
    }

    @Test
    void releasesAreOnlyForProjectGroups() {
        when(group.getTrack()).thenReturn(Track.THESIS);
        assertEquals(HttpStatus.BAD_REQUEST,
                statusOf(fail(() -> service.linkRepository(USER, GROUP, "https://github.com/own/repo"))));
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(fail(() -> service.saveGithubLogin(USER, GROUP, "abc"))));
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(fail(() -> service.publish(USER, GROUP, Phase.FINAL, request()))));
    }

    // ---------- GitHub username ----------

    @Test
    void savesNewGithubUsername() {
        GithubAccountView view = service.saveGithubLogin(USER, GROUP, "  stu-dent ");
        assertEquals("stu-dent", view.githubLogin());
        verify(accounts).save(any(MemberGithubAccount.class));
    }

    @Test
    void changesExistingGithubUsername() {
        MemberGithubAccount existing = new MemberGithubAccount(group, student, "old");
        when(accounts.findByGroup_IdAndUser_Id(GROUP, USER)).thenReturn(Optional.of(existing));
        when(accounts.findByGroup_IdAndGithubLoginIgnoreCase(GROUP, "newname")).thenReturn(Optional.empty());
        service.saveGithubLogin(USER, GROUP, "newname");
        assertEquals("newname", existing.getGithubLogin());
    }

    @Test
    void invalidGithubUsernameIsBadRequest() {
        for (String bad : new String[] {"", "  ", "-abc", "a b", "a_b", "x".repeat(40)}) {
            assertEquals(HttpStatus.BAD_REQUEST, statusOf(fail(() -> service.saveGithubLogin(USER, GROUP, bad))), bad);
        }
        verify(accounts, never()).save(any());
    }

    @Test
    void usernameOfAnotherMemberIsConflict() {
        AppUser other = mock(AppUser.class);
        when(other.getId()).thenReturn(99L);
        when(accounts.findByGroup_IdAndGithubLoginIgnoreCase(GROUP, "taken"))
                .thenReturn(Optional.of(new MemberGithubAccount(group, other, "taken")));
        assertEquals(HttpStatus.CONFLICT, statusOf(fail(() -> service.saveGithubLogin(USER, GROUP, "taken"))));
    }

    @Test
    void ownUsernameCanBeSavedAgain() {
        MemberGithubAccount mine = new MemberGithubAccount(group, student, "mine");
        when(accounts.findByGroup_IdAndGithubLoginIgnoreCase(GROUP, "mine")).thenReturn(Optional.of(mine));
        when(accounts.findByGroup_IdAndUser_Id(GROUP, USER)).thenReturn(Optional.of(mine));
        assertEquals("mine", service.saveGithubLogin(USER, GROUP, "mine").githubLogin());
    }

    // ---------- publish: refusals ----------

    @Test
    void publishNeedsLinkedRepository() {
        assertEquals(HttpStatus.CONFLICT, statusOf(fail(() -> service.publish(USER, GROUP, Phase.FINAL, request()))));
    }

    @Test
    void publishIsRefusedWhenWindowIsNotOpen() {
        repoLinked();
        when(windows.checkSubmission(eq(GROUP), any(), any()))
                .thenReturn(new SubmissionCheck(false, false, "The submission window has closed"));
        ResponseStatusException e = fail(() -> service.publish(USER, GROUP, Phase.FINAL, request()));
        assertEquals(HttpStatus.CONFLICT, statusOf(e));
        assertTrue(e.getReason().contains("closed"));
        verify(github, never()).findTag(any(), any(), any());
    }

    @Test
    void publishIsRefusedInTheLatePeriod() {
        repoLinked();
        when(windows.checkSubmission(eq(GROUP), any(), any()))
                .thenReturn(new SubmissionCheck(true, true, "Window is closed; late submission is allowed"));
        assertEquals(HttpStatus.CONFLICT, statusOf(fail(() -> service.publish(USER, GROUP, Phase.FINAL, request()))));
    }

    @Test
    void publishRejectsBadInput() {
        repoLinked();
        windowOpen();
        for (ReleaseRequest bad : List.of(
                new ReleaseRequest("bad tag", "T", "N", "https://x.com"),
                new ReleaseRequest("v1..0", "T", "N", "https://x.com"),
                new ReleaseRequest("v1/", "T", "N", "https://x.com"),
                new ReleaseRequest("v1.0", "   ", "N", "https://x.com"),
                new ReleaseRequest("v1.0", "T", "   ", "https://x.com"),
                new ReleaseRequest("v1.0", "T", "N", "ftp://x.com/video"),
                new ReleaseRequest("v1.0", "T", "N", "not a link"))) {
            assertEquals(HttpStatus.BAD_REQUEST, statusOf(fail(() -> service.publish(USER, GROUP, Phase.FINAL, bad))),
                    bad.toString());
        }
        verify(github, never()).findTag(any(), any(), any());
    }

    @Test
    void publishRejectsUnknownTag() {
        repoLinked();
        windowOpen();
        when(github.findTag("own", "repo", "v1.0")).thenReturn(Optional.empty());
        ResponseStatusException e = fail(() -> service.publish(USER, GROUP, Phase.FINAL, request()));
        assertEquals(HttpStatus.BAD_REQUEST, statusOf(e));
        assertTrue(e.getReason().contains("v1.0"));
        verify(releases, never()).save(any());
    }

    @Test
    void publishWhenGitHubIsDownIsBadGateway() {
        repoLinked();
        windowOpen();
        when(github.findTag("own", "repo", "v1.0")).thenThrow(new GitHubException("down"));
        assertEquals(HttpStatus.BAD_GATEWAY, statusOf(fail(() -> service.publish(USER, GROUP, Phase.FINAL, request()))));
    }

    @Test
    void tagOfAnotherPhaseIsConflict() {
        repoLinked();
        windowOpen();
        tagExists();
        ProjectRelease other = mock(ProjectRelease.class);
        when(other.getId()).thenReturn(8L);
        when(releases.findByRepository_IdAndTagName(any(), eq("v1.0"))).thenReturn(Optional.of(other));
        assertEquals(HttpStatus.CONFLICT, statusOf(fail(() -> service.publish(USER, GROUP, Phase.FINAL, request()))));
        verify(releases, never()).save(any());
    }

    // ---------- publish: success ----------

    @Test
    void publishCreatesReleaseAndSavesCommitCounts() {
        repoLinked();
        windowOpen();
        tagExists();
        when(github.commitsUpTo("own", "repo", "abc123")).thenReturn(List.of(
                new AuthorCommits("stu-dent", 7, LocalDateTime.of(2026, 12, 1, 10, 0)),
                new AuthorCommits("stranger", 2, null)));
        when(accounts.findByGroup_IdAndGithubLoginIgnoreCase(GROUP, "stu-dent"))
                .thenReturn(Optional.of(new MemberGithubAccount(group, student, "stu-dent")));
        when(accounts.findByGroup_IdAndGithubLoginIgnoreCase(GROUP, "stranger")).thenReturn(Optional.empty());

        ProjectReleaseView view = service.publish(USER, GROUP, Phase.PRE_THESIS_1, request());

        assertEquals("v1.0", view.tagName());
        assertEquals("abc123", view.tagCommitSha());
        assertEquals(Phase.PRE_THESIS_1, view.phase());
        assertEquals("https://github.com/own/repo/tree/v1.0", view.tagUrl());
        verify(summaries, org.mockito.Mockito.times(2)).save(any(ReleaseCommitSummary.class));
        verify(summaries, never()).deleteByReleaseId(any());
    }

    @Test
    void publishAgainEditsTheReleaseAndRebuildsTheSummary() {
        repoLinked();
        windowOpen();
        tagExists();
        ProjectRelease existing = mock(ProjectRelease.class);
        when(existing.getId()).thenReturn(7L);
        when(existing.getPhase()).thenReturn(Phase.FINAL);
        when(existing.getRepository()).thenReturn(repo);
        when(existing.getPublishedBy()).thenReturn(student);
        when(releases.findByGroup_Id(GROUP)).thenReturn(List.of(existing));
        when(releases.findByRepository_IdAndTagName(any(), eq("v1.0"))).thenReturn(Optional.of(existing));
        when(github.commitsUpTo("own", "repo", "abc123"))
                .thenReturn(List.of(new AuthorCommits("stu-dent", 3, null)));
        when(accounts.findByGroup_IdAndGithubLoginIgnoreCase(any(), any())).thenReturn(Optional.empty());

        service.publish(USER, GROUP, Phase.FINAL, request());

        verify(existing).update("v1.0", "abc123", "First prototype", "Login and reports work.", "https://youtu.be/abc");
        verify(summaries).deleteByReleaseId(7L);
        verify(summaries).save(any(ReleaseCommitSummary.class));
    }

    // ---------- overview ----------

    @Test
    void overviewWithoutRepositoryAsksToLinkIt() {
        when(access.requireReadAccess(USER, GROUP)).thenReturn(new Access(student, group, Viewer.MEMBER));
        ReleaseOverviewView view = service.overview(USER, GROUP);
        assertNull(view.repository());
        assertEquals(3, view.phases().size());
        assertTrue(view.phases().stream().noneMatch(p -> p.canPublish()));
        assertEquals("Link the GitHub repository first", view.phases().get(0).note());
    }

    @Test
    void memberCanPublishWhileTheWindowIsOpen() {
        when(access.requireReadAccess(USER, GROUP)).thenReturn(new Access(student, group, Viewer.MEMBER));
        repoLinked();
        windowOpen();
        ReleaseOverviewView view = service.overview(USER, GROUP);
        assertEquals("own", view.repository().ownerName());
        assertTrue(view.phases().stream().allMatch(p -> p.canPublish()));
    }

    @Test
    void supervisorSeesTheReleasesButCannotPublish() {
        AppUser supervisor = mock(AppUser.class);
        when(access.requireReadAccess(USER, GROUP)).thenReturn(new Access(supervisor, group, Viewer.SUPERVISOR));
        repoLinked();
        windowOpen();
        ReleaseOverviewView view = service.overview(USER, GROUP);
        assertFalse(view.phases().get(0).canPublish());
    }

    @Test
    void closedWindowLocksAnExistingRelease() {
        when(access.requireReadAccess(USER, GROUP)).thenReturn(new Access(student, group, Viewer.MEMBER));
        repoLinked();
        when(windows.checkSubmission(eq(GROUP), any(), any()))
                .thenReturn(new SubmissionCheck(false, false, "The submission window has closed"));
        ProjectRelease existing = mock(ProjectRelease.class);
        when(existing.getId()).thenReturn(7L);
        when(existing.getPhase()).thenReturn(Phase.FINAL);
        when(existing.getRepository()).thenReturn(repo);
        when(existing.getPublishedBy()).thenReturn(student);
        when(releases.findByGroup_Id(GROUP)).thenReturn(List.of(existing));
        ReleaseOverviewView view = service.overview(USER, GROUP);
        var finalPhase = view.phases().stream().filter(p -> p.phase() == Phase.FINAL).findFirst().orElseThrow();
        assertFalse(finalPhase.canPublish());
        assertTrue(finalPhase.note().startsWith("Locked"));
    }
}
