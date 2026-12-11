package com.thesismate.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.thesismate.dto.InternshipDtos.EvaluationRequest;
import com.thesismate.dto.InternshipDtos.PortalView;
import com.thesismate.service.IndustryPortalService;

import jakarta.validation.Valid;

/**
 * F22: what the industry supervisor does with a secure link. There is no login: the unguessable token in
 * the path is the credential. SecurityConfig lets /api/public/** through without a session and without CSRF.
 */
@RestController
@RequestMapping("/api/public/industry/{token}")
public class IndustryPortalController {

    private final IndustryPortalService portal;

    public IndustryPortalController(IndustryPortalService portal) {
        this.portal = portal;
    }

    @GetMapping
    public PortalView view(@PathVariable String token) {
        return portal.view(token);
    }

    @PostMapping("/entries/{entryId}/verify")
    public PortalView verify(@PathVariable String token, @PathVariable Long entryId) {
        return portal.verify(token, entryId);
    }

    @PostMapping("/evaluation")
    public PortalView evaluate(@PathVariable String token, @Valid @RequestBody EvaluationRequest request) {
        return portal.submitEvaluation(token, request);
    }
}
