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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.InternshipDtos.InternshipSummary;
import com.thesismate.dto.InternshipDtos.LinkIssuedView;
import com.thesismate.dto.InternshipDtos.LogbookRequest;
import com.thesismate.dto.InternshipDtos.LogbookView;
import com.thesismate.dto.InternshipDtos.MarkRequest;
import com.thesismate.dto.InternshipDtos.WeekView;
import com.thesismate.dto.InternshipDtos.WeightsRequest;
import com.thesismate.dto.InternshipDtos.WeightsView;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.IndustryLinkService;
import com.thesismate.service.InternshipEvaluationService;
import com.thesismate.service.LogbookService;

import jakarta.validation.Valid;

/**
 * F22: the intern's logbook, link sending, the internal supervisor's marks and the coordinator's weights.
 * SecurityConfig limits /api/supervisor/** and /api/coordinator/** and /api/chairperson/** to those roles;
 * the services check the finer rules (whose placement it is).
 */
@RestController
@RequestMapping("/api")
public class InternshipController {

    private final LogbookService logbook;
    private final IndustryLinkService links;
    private final InternshipEvaluationService evaluation;
    private final AppUserRepository users;

    public InternshipController(LogbookService logbook, IndustryLinkService links,
                                InternshipEvaluationService evaluation, AppUserRepository users) {
        this.logbook = logbook;
        this.links = links;
        this.evaluation = evaluation;
        this.users = users;
    }

    // ---- intern ----

    @GetMapping("/internship/logbook")
    public LogbookView myLogbook(Authentication auth) {
        return logbook.myLogbook(currentUserId(auth));
    }

    @PutMapping("/internship/logbook/weeks/{week}")
    public WeekView saveWeek(@PathVariable int week, @Valid @RequestBody LogbookRequest request,
                             Authentication auth) {
        return logbook.saveWeek(currentUserId(auth), week, request);
    }

    @PostMapping("/internship/industry-link")
    public LinkIssuedView sendMyLink(Authentication auth) {
        return links.issueForIntern(currentUserId(auth));
    }

    // ---- anyone allowed to read a placement (the service decides) ----

    @GetMapping("/internships/{placementId}/logbook")
    public LogbookView staffLogbook(@PathVariable Long placementId, Authentication auth) {
        return logbook.staffLogbook(currentUserId(auth), placementId);
    }

    // ---- internal supervisor ----

    @GetMapping("/supervisor/internships")
    public List<InternshipSummary> mine(Authentication auth) {
        return evaluation.forSupervisor(currentUserId(auth));
    }

    @PostMapping("/supervisor/internships/{placementId}/industry-link")
    public LinkIssuedView sendLinkAsSupervisor(@PathVariable Long placementId, Authentication auth) {
        return links.issueForStaff(currentUserId(auth), placementId);
    }

    @PutMapping("/supervisor/internships/{placementId}/mark")
    public InternshipSummary enterMark(@PathVariable Long placementId, @Valid @RequestBody MarkRequest request,
                                       Authentication auth) {
        return evaluation.enterMark(currentUserId(auth), placementId, request.mark(), request.comment());
    }

    // ---- coordinator and chairperson ----

    @GetMapping("/coordinator/internships")
    public List<InternshipSummary> forCoordinator() {
        return evaluation.forCommittee();
    }

    @GetMapping("/chairperson/internships")
    public List<InternshipSummary> forChairperson() {
        return evaluation.forCommittee();
    }

    @PostMapping("/coordinator/internships/{placementId}/industry-link")
    public LinkIssuedView sendLinkAsCoordinator(@PathVariable Long placementId, Authentication auth) {
        return links.issueForStaff(currentUserId(auth), placementId);
    }

    @GetMapping("/coordinator/evaluation-weights")
    public WeightsView weights() {
        return evaluation.currentWeights();
    }

    @PutMapping("/coordinator/evaluation-weights")
    public WeightsView updateWeights(@Valid @RequestBody WeightsRequest request, Authentication auth) {
        return evaluation.updateWeights(currentUserId(auth), request.internalWeight(), request.industryWeight());
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}
