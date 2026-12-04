package com.thesismate.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.ApplyTopicRequest;
import com.thesismate.dto.SupervisionRequestResponse;
import com.thesismate.dto.TopicPostRequest;
import com.thesismate.dto.TopicPostView;
import com.thesismate.model.Track;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.TopicBoardService;

import jakarta.validation.Valid;

/** F5: the topic and idea board. /api/supervisor/** is limited to SUPERVISOR by SecurityConfig. */
@RestController
@RequestMapping("/api")
public class TopicBoardController {

    private final TopicBoardService service;
    private final AppUserRepository users;

    public TopicBoardController(TopicBoardService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping("/topic-posts")
    public List<TopicPostView> board(@RequestParam String semester,
                                     @RequestParam(required = false) Track track,
                                     @RequestParam(defaultValue = "false") boolean openOnly,
                                     Authentication auth) {
        return service.board(currentUserId(auth), semester, track, openOnly);
    }

    @PostMapping("/topic-posts/{postId}/apply")
    @ResponseStatus(HttpStatus.CREATED)
    public SupervisionRequestResponse apply(@PathVariable Long postId,
                                            @Valid @RequestBody ApplyTopicRequest request,
                                            Authentication auth) {
        return service.apply(currentUserId(auth), postId, request.pitch());
    }

    @GetMapping("/supervisor/topic-posts")
    public List<TopicPostView> mine(Authentication auth) {
        return service.mine(currentUserId(auth));
    }

    @PostMapping("/supervisor/topic-posts")
    @ResponseStatus(HttpStatus.CREATED)
    public TopicPostView create(@Valid @RequestBody TopicPostRequest request, Authentication auth) {
        return service.create(currentUserId(auth), request);
    }

    @PutMapping("/supervisor/topic-posts/{postId}")
    public TopicPostView update(@PathVariable Long postId, @Valid @RequestBody TopicPostRequest request,
                                Authentication auth) {
        return service.update(currentUserId(auth), postId, request);
    }

    @PostMapping("/supervisor/topic-posts/{postId}/close")
    public TopicPostView close(@PathVariable Long postId, Authentication auth) {
        return service.close(currentUserId(auth), postId);
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}
