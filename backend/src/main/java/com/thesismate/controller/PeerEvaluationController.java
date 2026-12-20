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

import com.thesismate.dto.PeerEvaluationDtos.GroupResult;
import com.thesismate.dto.PeerEvaluationDtos.PeerEvaluationView;
import com.thesismate.dto.PeerEvaluationDtos.RoundView;
import com.thesismate.dto.PeerEvaluationDtos.SubmitRequest;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.PeerEvaluationService;

import jakarta.validation.Valid;

/**
 * F9: peer contribution evaluation. The rules live in PeerEvaluationService.
 * SecurityConfig limits /api/supervisor/** to supervisors; the member routes check group membership in the service.
 */
@RestController
@RequestMapping("/api")
public class PeerEvaluationController {

    private final PeerEvaluationService service;
    private final AppUserRepository users;

    public PeerEvaluationController(PeerEvaluationService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    /** The member's milestones and who they still have to rate. */
    @GetMapping("/groups/{groupId}/peer-evaluation")
    public PeerEvaluationView mine(@PathVariable Long groupId, Authentication auth) {
        return service.myRounds(currentUserId(auth), groupId);
    }

    @PostMapping("/milestones/{milestoneId}/peer-ratings")
    @ResponseStatus(HttpStatus.CREATED)
    public RoundView submit(@PathVariable Long milestoneId, @Valid @RequestBody SubmitRequest request,
                            Authentication auth) {
        return service.submit(currentUserId(auth), milestoneId, request);
    }

    /** Aggregated results for the supervisor's groups. */
    @GetMapping("/supervisor/peer-evaluation")
    public List<GroupResult> forSupervisor(Authentication auth) {
        return service.forSupervisor(currentUserId(auth));
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}
