package com.thesismate.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.AcceptanceDtos.AcceptanceView;
import com.thesismate.dto.AcceptanceDtos.DemoRequest;
import com.thesismate.dto.AcceptanceDtos.DemoView;
import com.thesismate.dto.AcceptanceDtos.MarkRequest;
import com.thesismate.dto.AcceptanceDtos.RequirementRequest;
import com.thesismate.dto.AcceptanceDtos.RequirementView;
import com.thesismate.dto.AcceptanceDtos.TestCaseRequest;
import com.thesismate.dto.AcceptanceDtos.TestCaseView;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.AcceptanceTestService;

import jakarta.validation.Valid;

/** F24: requirements, acceptance test cases and project demos. The service checks membership and who may mark. */
@RestController
@RequestMapping("/api")
public class AcceptanceTestController {

    private final AcceptanceTestService service;
    private final AppUserRepository users;

    public AcceptanceTestController(AcceptanceTestService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    // ---- group side ----

    @GetMapping("/groups/{groupId}/acceptance-tests")
    public AcceptanceView overview(@PathVariable Long groupId, Authentication auth) {
        return service.overview(currentUserId(auth), groupId);
    }

    @PostMapping("/groups/{groupId}/requirements")
    @ResponseStatus(HttpStatus.CREATED)
    public RequirementView addRequirement(@PathVariable Long groupId, @Valid @RequestBody RequirementRequest request,
                                          Authentication auth) {
        return service.addRequirement(currentUserId(auth), groupId, request);
    }

    @PutMapping("/requirements/{requirementId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void renameRequirement(@PathVariable Long requirementId, @Valid @RequestBody RequirementRequest request,
                                  Authentication auth) {
        service.renameRequirement(currentUserId(auth), requirementId, request);
    }

    @DeleteMapping("/requirements/{requirementId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteRequirement(@PathVariable Long requirementId, Authentication auth) {
        service.deleteRequirement(currentUserId(auth), requirementId);
    }

    @PostMapping("/requirements/{requirementId}/test-cases")
    @ResponseStatus(HttpStatus.CREATED)
    public TestCaseView addTestCase(@PathVariable Long requirementId, @Valid @RequestBody TestCaseRequest request,
                                    Authentication auth) {
        return service.addTestCase(currentUserId(auth), requirementId, request);
    }

    @PutMapping("/test-cases/{testCaseId}")
    public TestCaseView updateTestCase(@PathVariable Long testCaseId, @Valid @RequestBody TestCaseRequest request,
                                       Authentication auth) {
        return service.updateTestCase(currentUserId(auth), testCaseId, request);
    }

    @DeleteMapping("/test-cases/{testCaseId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTestCase(@PathVariable Long testCaseId, Authentication auth) {
        service.deleteTestCase(currentUserId(auth), testCaseId);
    }

    // ---- demos ----

    @PostMapping("/groups/{groupId}/demos")
    @ResponseStatus(HttpStatus.CREATED)
    public DemoView schedule(@PathVariable Long groupId, @Valid @RequestBody DemoRequest request, Authentication auth) {
        return service.schedule(currentUserId(auth), groupId, request);
    }

    @GetMapping("/demos/mine")
    public List<DemoView> mine(Authentication auth) {
        return service.demosFor(currentUserId(auth));
    }

    @PostMapping("/demos/{demoId}/cancel")
    public DemoView cancel(@PathVariable Long demoId, Authentication auth) {
        return service.cancel(currentUserId(auth), demoId);
    }

    @PutMapping("/demos/{demoId}/results/{testCaseId}")
    public DemoView mark(@PathVariable Long demoId, @PathVariable Long testCaseId,
                         @Valid @RequestBody MarkRequest request, Authentication auth) {
        return service.mark(currentUserId(auth), demoId, testCaseId, request);
    }

    @PostMapping("/demos/{demoId}/complete")
    public DemoView complete(@PathVariable Long demoId, Authentication auth) {
        return service.complete(currentUserId(auth), demoId);
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}
