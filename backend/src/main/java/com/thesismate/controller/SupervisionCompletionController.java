package com.thesismate.controller;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.thesismate.dto.SupervisionCompletionResponse;
import com.thesismate.service.SupervisionCompletionService;

/** F7: the coordinator formally completes a group's supervision (SecurityConfig limits /api/coordinator/**). */
@RestController
@RequestMapping("/api/coordinator/groups")
public class SupervisionCompletionController {

    private final SupervisionCompletionService service;

    public SupervisionCompletionController(SupervisionCompletionService service) {
        this.service = service;
    }

    @PostMapping("/{groupId}/complete-supervision")
    public SupervisionCompletionResponse complete(@PathVariable Long groupId) {
        return new SupervisionCompletionResponse(groupId, service.completeForCoordinator(groupId));
    }
}