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

import com.thesismate.dto.RatingDtos.HideRequest;
import com.thesismate.dto.RatingDtos.ModerationView;
import com.thesismate.dto.RatingDtos.RateRequest;
import com.thesismate.dto.RatingDtos.RateableView;
import com.thesismate.dto.RatingDtos.SummaryView;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.SupervisorRatingService;

import jakarta.validation.Valid;

/** F4: verified ratings. /api/coordinator/** is limited to COORDINATOR by SecurityConfig. */
@RestController
@RequestMapping("/api")
public class SupervisorRatingController {

    private final SupervisorRatingService service;
    private final AppUserRepository users;

    public SupervisorRatingController(SupervisorRatingService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    @GetMapping("/ratings/rateable")
    public List<RateableView> rateable(Authentication auth) {
        return service.rateable(currentUserId(auth));
    }

    @PostMapping("/ratings")
    @ResponseStatus(HttpStatus.CREATED)
    public RateableView rate(@Valid @RequestBody RateRequest request, Authentication auth) {
        return service.rate(currentUserId(auth), request.allocationId(), request.score(), request.comment());
    }

    @GetMapping("/ratings/supervisors/{supervisorId}")
    public SummaryView summary(@PathVariable Long supervisorId) {
        return service.summary(supervisorId);
    }

    @GetMapping("/coordinator/ratings")
    public List<ModerationView> all() {
        return service.allForCoordinator();
    }

    @PostMapping("/coordinator/ratings/{ratingId}/hide")
    public ModerationView hide(@PathVariable Long ratingId, @Valid @RequestBody HideRequest request,
                               Authentication auth) {
        return service.hide(currentUserId(auth), ratingId, request.reason());
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}
