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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.EvaluationDtos.AssignmentView;
import com.thesismate.dto.EvaluationDtos.CoordinatorEvaluationView;
import com.thesismate.dto.EvaluationDtos.CreatePanelRequest;
import com.thesismate.dto.EvaluationDtos.EvaluatorsRequest;
import com.thesismate.dto.EvaluationDtos.GroupEvaluationView;
import com.thesismate.dto.EvaluationDtos.PanelView;
import com.thesismate.dto.EvaluationDtos.SubmitScoresRequest;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.EvaluationService;

import jakarta.validation.Valid;

/**
 * F19: evaluation panels, rubric scores and results. SecurityConfig limits /api/coordinator/** and
 * /api/supervisor/**; an evaluator can be any faculty member, so the service checks who is on the panel.
 */
@RestController
@RequestMapping("/api")
public class EvaluationController {

    private final EvaluationService service;
    private final AppUserRepository users;

    public EvaluationController(EvaluationService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    // ---- coordinator ----

    @GetMapping("/coordinator/evaluation-panels")
    public CoordinatorEvaluationView overview() {
        return service.coordinatorView();
    }

    @PostMapping("/coordinator/evaluation-panels")
    @ResponseStatus(HttpStatus.CREATED)
    public PanelView create(@Valid @RequestBody CreatePanelRequest request, Authentication auth) {
        return service.createPanel(currentUserId(auth), request);
    }

    @PutMapping("/coordinator/evaluation-panels/{panelId}/evaluators")
    public PanelView changeEvaluators(@PathVariable Long panelId, @Valid @RequestBody EvaluatorsRequest request) {
        return service.changeEvaluators(panelId, request.evaluatorIds());
    }

    // ---- evaluators ----

    @GetMapping("/evaluations/mine")
    public List<AssignmentView> mine(Authentication auth) {
        return service.assignmentsOf(currentUserId(auth));
    }

    @PostMapping("/evaluations/{panelId}/scores")
    public AssignmentView submit(@PathVariable Long panelId, @Valid @RequestBody SubmitScoresRequest request,
                                 Authentication auth) {
        return service.submit(currentUserId(auth), panelId, request);
    }

    // ---- results ----

    @GetMapping("/groups/{groupId}/evaluations")
    public List<GroupEvaluationView> ofGroup(@PathVariable Long groupId, Authentication auth) {
        return service.groupResults(currentUserId(auth), groupId);
    }

    @GetMapping("/supervisor/evaluations")
    public List<GroupEvaluationView> supervised(Authentication auth) {
        return service.supervisedResults(currentUserId(auth));
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}
