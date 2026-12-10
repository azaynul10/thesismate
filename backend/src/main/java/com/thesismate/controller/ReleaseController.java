package com.thesismate.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.GithubAccountView;
import com.thesismate.dto.GithubLoginRequest;
import com.thesismate.dto.LinkRepositoryRequest;
import com.thesismate.dto.ProjectReleaseView;
import com.thesismate.dto.ProjectRepositoryView;
import com.thesismate.dto.ReleaseOverviewView;
import com.thesismate.dto.ReleaseRequest;
import com.thesismate.model.Phase;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.ReleaseService;

import jakarta.validation.Valid;

/** F23: GitHub repository, GitHub usernames and phase releases of a Project group. Rules are in ReleaseService. */
@RestController
@RequestMapping("/api/groups/{groupId}")
public class ReleaseController {

    private final ReleaseService service;
    private final AppUserRepository users;

    public ReleaseController(ReleaseService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping("/project-releases")
    public ReleaseOverviewView overview(@PathVariable Long groupId, Authentication auth) {
        return service.overview(currentUserId(auth), groupId);
    }

    @PutMapping("/project-repository")
    public ProjectRepositoryView linkRepository(@PathVariable Long groupId,
                                                @Valid @RequestBody LinkRepositoryRequest request, Authentication auth) {
        return service.linkRepository(currentUserId(auth), groupId, request.repoUrl());
    }

    @PutMapping("/github-account")
    public GithubAccountView saveGithubLogin(@PathVariable Long groupId,
                                             @Valid @RequestBody GithubLoginRequest request, Authentication auth) {
        return service.saveGithubLogin(currentUserId(auth), groupId, request.githubLogin());
    }

    /** Publishes the release of a phase, or edits it before the deadline. */
    @PutMapping("/project-releases/{phase}")
    public ProjectReleaseView publish(@PathVariable Long groupId, @PathVariable Phase phase,
                                      @Valid @RequestBody ReleaseRequest request, Authentication auth) {
        return service.publish(currentUserId(auth), groupId, phase, request);
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}
