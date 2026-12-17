package com.thesismate.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.RegisteredTopicView;
import com.thesismate.dto.SimilarityResultView;
import com.thesismate.dto.TopicCheckRequest;
import com.thesismate.dto.TopicRegistrationResult;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.TopicSimilarityService;

import jakarta.validation.Valid;

/** F14: topic similarity check and topic registration. The rules live in TopicSimilarityService. */
@RestController
@RequestMapping("/api")
public class TopicSimilarityController {

    private final TopicSimilarityService service;
    private final AppUserRepository users;

    public TopicSimilarityController(TopicSimilarityService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    /** Compare a title and abstract with existing topics. Saves nothing. */
    @PostMapping("/topic-similarity/check")
    public SimilarityResultView check(@Valid @RequestBody TopicCheckRequest request, Authentication auth) {
        return service.check(currentUserId(auth), request.title(), request.abstractText());
    }

    /** The topic registered by the caller's group, or 204 when there is none. */
    @GetMapping("/registered-topic")
    public ResponseEntity<RegisteredTopicView> mine(Authentication auth) {
        RegisteredTopicView topic = service.mine(currentUserId(auth));
        return topic == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(topic);
    }

    /** Register or replace the group's topic; the response also carries the similarity warning. */
    @PutMapping("/registered-topic")
    public TopicRegistrationResult register(@Valid @RequestBody TopicCheckRequest request, Authentication auth) {
        return service.register(currentUserId(auth), request.title(), request.abstractText());
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}
