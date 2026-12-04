package com.thesismate.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.ReviewMessageRequest;
import com.thesismate.dto.ReviewThreadRequest;
import com.thesismate.dto.ReviewThreadView;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.ReviewService;

import jakarta.validation.Valid;

/** F12: review threads on report versions. Access rules are checked in ReviewService. */
@RestController
@RequestMapping("/api")
public class ReviewController {

    private final ReviewService service;
    private final AppUserRepository users;

    public ReviewController(ReviewService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping("/report-versions/{versionId}/review-threads")
    public List<ReviewThreadView> list(@PathVariable Long versionId, Authentication auth) {
        return service.list(currentUserId(auth), versionId);
    }

    @PostMapping("/report-versions/{versionId}/review-threads")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewThreadView open(@PathVariable Long versionId, @Valid @RequestBody ReviewThreadRequest request,
                                 Authentication auth) {
        return service.open(currentUserId(auth), versionId, request);
    }

    @PostMapping("/review-threads/{threadId}/messages")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewThreadView reply(@PathVariable Long threadId, @Valid @RequestBody ReviewMessageRequest request,
                                  Authentication auth) {
        return service.reply(currentUserId(auth), threadId, request);
    }

    @PostMapping("/review-threads/{threadId}/resolve")
    public ReviewThreadView resolve(@PathVariable Long threadId, Authentication auth) {
        return service.resolve(currentUserId(auth), threadId);
    }

    @PostMapping("/review-threads/{threadId}/request-revision")
    public ReviewThreadView requestRevision(@PathVariable Long threadId, Authentication auth) {
        return service.requestRevision(currentUserId(auth), threadId);
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}
