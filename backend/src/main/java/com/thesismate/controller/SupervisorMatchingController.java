package com.thesismate.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.MatchResultView;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.SupervisorMatchingService;

/** F3: GET /api/groups/{id}/matches?interests=Machine Learning,NLP */
@RestController
@RequestMapping("/api/groups")
public class SupervisorMatchingController {

    private final SupervisorMatchingService service;
    private final AppUserRepository users;

    public SupervisorMatchingController(SupervisorMatchingService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping("/{groupId}/matches")
    public MatchResultView matches(@PathVariable Long groupId,
                                   @RequestParam(required = false) List<String> interests,
                                   Authentication auth) {
        Long userId = users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
        return service.match(userId, groupId, interests);
    }
}
