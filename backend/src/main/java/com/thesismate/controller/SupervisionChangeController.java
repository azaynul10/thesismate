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

import com.thesismate.dto.CreateChangeRequest;
import com.thesismate.dto.RejectRequest;
import com.thesismate.dto.SupervisionChangeResponse;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.SupervisionChangeService;

import jakarta.validation.Valid;

/** F8: supervisor change requests. The rules live in SupervisionChangeService. */
@RestController
@RequestMapping("/api")
public class SupervisionChangeController {

    private final SupervisionChangeService service;
    private final AppUserRepository users;

    public SupervisionChangeController(SupervisionChangeService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    // ---- group side ----

    @PostMapping("/groups/{groupId}/change-requests")
    @ResponseStatus(HttpStatus.CREATED)
    public SupervisionChangeResponse create(@PathVariable Long groupId,
                                            @Valid @RequestBody CreateChangeRequest request,
                                            Authentication auth) {
        return service.create(currentUserId(auth), groupId, request.allocationId(),
                request.newSupervisorId(), request.reason());
    }

    @GetMapping("/groups/{groupId}/change-requests")
    public List<SupervisionChangeResponse> groupChanges(@PathVariable Long groupId, Authentication auth) {
        return service.getGroupChanges(currentUserId(auth), groupId);
    }

    @PostMapping("/change-requests/{changeId}/withdraw")
    public SupervisionChangeResponse withdraw(@PathVariable Long changeId, Authentication auth) {
        return service.withdraw(currentUserId(auth), changeId);
    }

    // ---- proposed supervisor (SecurityConfig limits /api/supervisor/** to SUPERVISOR) ----

    @GetMapping("/supervisor/change-requests")
    public List<SupervisionChangeResponse> pendingForSupervisor(Authentication auth) {
        return service.getPendingForSupervisor(currentUserId(auth));
    }

    @PostMapping("/supervisor/change-requests/{changeId}/accept")
    public SupervisionChangeResponse supervisorAccept(@PathVariable Long changeId, Authentication auth) {
        return service.supervisorAccept(currentUserId(auth), changeId);
    }

    @PostMapping("/supervisor/change-requests/{changeId}/reject")
    public SupervisionChangeResponse supervisorReject(@PathVariable Long changeId,
                                                      @Valid @RequestBody RejectRequest request,
                                                      Authentication auth) {
        return service.supervisorReject(currentUserId(auth), changeId, request.reason());
    }

    // ---- coordinator (SecurityConfig limits /api/coordinator/** to COORDINATOR) ----

    @GetMapping("/coordinator/change-requests")
    public List<SupervisionChangeResponse> pendingForCoordinator() {
        return service.getPendingForCoordinator();
    }

    @PostMapping("/coordinator/change-requests/{changeId}/approve")
    public SupervisionChangeResponse approve(@PathVariable Long changeId, Authentication auth) {
        return service.approve(currentUserId(auth), changeId);
    }

    @PostMapping("/coordinator/change-requests/{changeId}/reject")
    public SupervisionChangeResponse coordinatorReject(@PathVariable Long changeId,
                                                       @Valid @RequestBody RejectRequest request,
                                                       Authentication auth) {
        return service.coordinatorReject(currentUserId(auth), changeId, request.reason());
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}