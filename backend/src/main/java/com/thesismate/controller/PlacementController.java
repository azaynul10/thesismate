package com.thesismate.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.ApprovePlacementRequest;
import com.thesismate.dto.CompanyView;
import com.thesismate.dto.PlacementRequest;
import com.thesismate.dto.PlacementView;
import com.thesismate.dto.RejectRequest;
import com.thesismate.model.PlacementApplication;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.PlacementService;

import jakarta.validation.Valid;

/** F21: internship placements. /api/chairperson/** is limited to CHAIRPERSON by SecurityConfig. */
@RestController
@RequestMapping("/api")
public class PlacementController {

    private final PlacementService service;
    private final AppUserRepository users;

    public PlacementController(PlacementService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping("/companies")
    public List<CompanyView> companies() {
        return service.approvedCompanies();
    }

    @GetMapping("/placements/me")
    public List<PlacementView> mine(Authentication auth) {
        return service.mine(currentUserId(auth));
    }

    @PostMapping("/placements")
    @ResponseStatus(HttpStatus.CREATED)
    public PlacementView submit(@Valid @RequestBody PlacementRequest request, Authentication auth) {
        return service.submit(currentUserId(auth), request);
    }

    @PostMapping("/placements/{id}/withdraw")
    public PlacementView withdraw(@PathVariable Long id, Authentication auth) {
        return service.withdraw(currentUserId(auth), id);
    }

    @GetMapping("/chairperson/placements")
    public List<PlacementView> forChairperson(@RequestParam(required = false) PlacementApplication.Status status) {
        return service.forChairperson(status);
    }

    @PostMapping("/chairperson/placements/{id}/approve")
    public PlacementView approve(@PathVariable Long id, @Valid @RequestBody ApprovePlacementRequest request,
                                 Authentication auth) {
        return service.approve(currentUserId(auth), id, request);
    }

    @PostMapping("/chairperson/placements/{id}/reject")
    public PlacementView reject(@PathVariable Long id, @Valid @RequestBody RejectRequest request,
                                Authentication auth) {
        return service.reject(currentUserId(auth), id, request.reason());
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}
