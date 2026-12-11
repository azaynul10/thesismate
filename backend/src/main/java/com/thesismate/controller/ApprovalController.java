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

import com.thesismate.dto.ApprovalItemView;
import com.thesismate.dto.DecisionRequest;
import com.thesismate.dto.DecisionView;
import com.thesismate.dto.DefenseApprovalView;
import com.thesismate.dto.DefenseListRequest;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.ApprovalService;

/** F13: approval queue, decisions with their log, and the final defense list. Rules live in ApprovalService. */
@RestController
@RequestMapping("/api")
public class ApprovalController {

    private final ApprovalService service;
    private final AppUserRepository users;

    public ApprovalController(ApprovalService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping("/approvals/queue")
    public List<ApprovalItemView> queue(Authentication auth) {
        return service.queue(currentUserId(auth));
    }

    @PostMapping("/reports/{reportId}/decisions")
    @ResponseStatus(HttpStatus.CREATED)
    public DecisionView decide(@PathVariable Long reportId, @RequestBody DecisionRequest request,
                               Authentication auth) {
        return service.decide(currentUserId(auth), reportId, request);
    }

    @GetMapping("/reports/{reportId}/decisions")
    public List<DecisionView> log(@PathVariable Long reportId, Authentication auth) {
        return service.log(currentUserId(auth), reportId);
    }

    @PostMapping("/defense-list")
    @ResponseStatus(HttpStatus.CREATED)
    public List<DefenseApprovalView> submitDefenseList(@RequestBody DefenseListRequest request, Authentication auth) {
        return service.submitDefenseList(currentUserId(auth), request == null ? null : request.groupIds());
    }

    @GetMapping("/defense-list")
    public List<DefenseApprovalView> defenseList(Authentication auth) {
        return service.defenseList(currentUserId(auth));
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}
