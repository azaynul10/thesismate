package com.thesismate.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.AcceptanceDtos.AcceptanceView;
import com.thesismate.dto.AcceptanceDtos.DemoCaseView;
import com.thesismate.dto.AcceptanceDtos.DemoRequest;
import com.thesismate.dto.AcceptanceDtos.DemoView;
import com.thesismate.dto.AcceptanceDtos.MarkRequest;
import com.thesismate.dto.AcceptanceDtos.RequirementRequest;
import com.thesismate.dto.AcceptanceDtos.RequirementView;
import com.thesismate.dto.AcceptanceDtos.TestCaseRequest;
import com.thesismate.dto.AcceptanceDtos.TestCaseView;
import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.AcceptanceTestCase;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.DemoResult;
import com.thesismate.model.DemoStatus;
import com.thesismate.model.NotificationType;
import com.thesismate.model.ProjectDemo;
import com.thesismate.model.ProjectRelease;
import com.thesismate.model.ProjectRequirement;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.TaskSource;
import com.thesismate.model.Track;
import com.thesismate.repository.AcceptanceTestCaseRepository;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.DemoResultRepository;
import com.thesismate.repository.EvaluationPanelRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.ProjectDemoRepository;
import com.thesismate.repository.ProjectReleaseRepository;
import com.thesismate.repository.ProjectRequirementRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.service.GroupAccessService.Access;

/**
 * F24: acceptance testing at project demos, for Project groups.
 * <ul>
 *   <li>Members write test cases, each linked to one of the group's requirements. Everything is frozen from the
 *       start of a demo until it is completed. A case that has a result is part of the record and stays as it is.</li>
 *   <li>A demo shows the F23 release of a phase, so it can only be scheduled when that release exists. It also needs
 *       at least one test case. A group has one scheduled demo at a time.</li>
 *   <li>From the scheduled time a supervisor of the group, or a member of its F19 panel for that phase, marks every
 *       case Pass or Fail. A failed case needs a note.</li>
 *   <li>Completing the demo needs every case marked. It fixes the pass rate and turns each failed case into an F16 task.</li>
 * </ul>
 */
@Service
public class AcceptanceTestService {

    private static final String STUDENT_PAGE = "/acceptance-tests";
    private static final String FACULTY_PAGE = "/demos";
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH);

    private final ProjectRequirementRepository requirements;
    private final AcceptanceTestCaseRepository testCases;
    private final ProjectDemoRepository demos;
    private final DemoResultRepository results;
    private final ProjectReleaseRepository releases;
    private final EvaluationPanelRepository panels;
    private final AllocationRepository allocations;
    private final GroupMemberRepository members;
    private final StudentGroupRepository groups;
    private final GroupAccessService access;
    private final MilestoneService milestones;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public AcceptanceTestService(ProjectRequirementRepository requirements, AcceptanceTestCaseRepository testCases,
                                 ProjectDemoRepository demos, DemoResultRepository results,
                                 ProjectReleaseRepository releases, EvaluationPanelRepository panels,
                                 AllocationRepository allocations, GroupMemberRepository members,
                                 StudentGroupRepository groups, GroupAccessService access, MilestoneService milestones,
                                 ApplicationEventPublisher events, Clock clock) {
        this.requirements = requirements;
        this.testCases = testCases;
        this.demos = demos;
        this.results = results;
        this.releases = releases;
        this.panels = panels;
        this.allocations = allocations;
        this.members = members;
        this.groups = groups;
        this.access = access;
        this.milestones = milestones;
        this.events = events;
        this.clock = clock;
    }

    // ---------- reading ----------

    @Transactional(readOnly = true)
    public AcceptanceView overview(Long userId, Long groupId) {
        Access a = access.requireReadAccess(userId, groupId);
        StudentGroup group = a.group();
        if (group.getTrack() != Track.PROJECT) {
            return new AcceptanceView(groupId, false, false, false, "Acceptance tests are for Project groups.",
                    List.of(), List.of(), List.of());
        }
        ProjectDemo open = demos.findFirstByGroup_IdAndStatus(groupId, DemoStatus.SCHEDULED).orElse(null);
        boolean active = group.getStatus() == StudentGroup.Status.ACTIVE;
        String notice = null;
        if (!active) {
            notice = "This group is no longer active.";
        } else if (open != null && started(open)) {
            notice = "The demo has started, so requirements and test cases cannot change until it is completed.";
        }
        Set<Long> tested = results.testedCaseIds(groupId);
        Map<Long, List<TestCaseView>> byRequirement = testCases
                .findByRequirement_Group_IdOrderByRequirement_NumberAscIdAsc(groupId).stream()
                .collect(Collectors.groupingBy(c -> c.getRequirement().getId(), Collectors.mapping(
                        c -> caseView(c, tested.contains(c.getId())), Collectors.toList())));
        List<RequirementView> reqs = requirements.findByGroup_IdOrderByNumberAsc(groupId).stream()
                .map(r -> new RequirementView(r.getId(), r.getNumber(), r.getTitle(),
                        byRequirement.getOrDefault(r.getId(), List.of()))).toList();
        return new AcceptanceView(groupId, true, a.isMember() && notice == null,
                a.isMember() && active && open == null, notice,
                releases.findByGroup_Id(groupId).stream().map(ProjectRelease::getPhase).sorted().toList(), reqs,
                demos.findByGroup_IdOrderByScheduledAtDescIdDesc(groupId).stream().map(d -> demoView(d, userId)).toList());
    }

    /** Demos a supervisor or panel member can mark or look back at. */
    @Transactional(readOnly = true)
    public List<DemoView> demosFor(Long userId) {
        return demos.findForMarker(userId).stream().map(d -> demoView(d, userId)).toList();
    }

    // ---------- requirements and test cases ----------

    @Transactional
    public RequirementView addRequirement(Long userId, Long groupId, RequirementRequest req) {
        Access a = requireEditor(userId, groupId);
        ProjectRequirement saved = requirements.save(new ProjectRequirement(a.group(),
                requirements.lastNumber(groupId) + 1, req.title().trim(), a.user(), now()));
        return new RequirementView(saved.getId(), saved.getNumber(), saved.getTitle(), List.of());
    }

    @Transactional
    public void renameRequirement(Long userId, Long requirementId, RequirementRequest req) {
        ProjectRequirement r = findRequirement(requirementId);
        requireEditor(userId, r.getGroup().getId());
        if (results.existsByTestCase_Requirement_Id(requirementId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This requirement was already tested at a demo and cannot change");
        }
        r.rename(req.title().trim());
        requirements.save(r);
    }

    @Transactional
    public void deleteRequirement(Long userId, Long requirementId) {
        ProjectRequirement r = findRequirement(requirementId);
        requireEditor(userId, r.getGroup().getId());
        if (testCases.existsByRequirement_Id(requirementId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Delete the test cases of this requirement first");
        }
        requirements.delete(r);
    }

    @Transactional
    public TestCaseView addTestCase(Long userId, Long requirementId, TestCaseRequest req) {
        ProjectRequirement r = findRequirement(requirementId);
        Access a = requireEditor(userId, r.getGroup().getId());
        return caseView(testCases.save(new AcceptanceTestCase(r, req.title().trim(), req.steps().trim(),
                req.expectedResult().trim(), a.user(), now())), false);
    }

    @Transactional
    public TestCaseView updateTestCase(Long userId, Long testCaseId, TestCaseRequest req) {
        AcceptanceTestCase c = requireUntested(userId, testCaseId);
        c.update(req.title().trim(), req.steps().trim(), req.expectedResult().trim());
        return caseView(testCases.save(c), false);
    }

    @Transactional
    public void deleteTestCase(Long userId, Long testCaseId) {
        AcceptanceTestCase c = requireUntested(userId, testCaseId);
        Long groupId = c.getRequirement().getGroup().getId();
        boolean demoWaiting = demos.findFirstByGroup_IdAndStatus(groupId, DemoStatus.SCHEDULED).isPresent();
        if (demoWaiting && testCases.findByRequirement_Group_IdOrderByRequirement_NumberAscIdAsc(groupId).size() == 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The scheduled demo needs at least one test case");
        }
        testCases.delete(c);
    }

    // ---------- demos ----------

    @Transactional
    public DemoView schedule(Long userId, Long groupId, DemoRequest req) {
        Access a = requireEditor(userId, groupId);
        if (demos.findFirstByGroup_IdAndStatus(groupId, DemoStatus.SCHEDULED).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Your group already has a scheduled demo");
        }
        ProjectRelease release = releases.findByGroup_Id(groupId).stream()
                .filter(r -> r.getPhase() == req.phase()).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Publish the " + EvaluationService.label(req.phase()) + " release before scheduling its demo"));
        if (!testCases.existsByRequirement_Group_Id(groupId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Write at least one test case before the demo");
        }
        if (!req.scheduledAt().isAfter(now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The demo must be in the future");
        }
        ProjectDemo saved = demos.saveAndFlush(
                new ProjectDemo(release, req.scheduledAt(), req.location().trim(), a.user(), now()));
        notifyAll(saved, userId, "Project demo scheduled", "Release " + release.getTagName() + " will be shown on "
                + req.scheduledAt().format(WHEN) + " at " + saved.getLocation() + ".");
        return demoView(saved, userId);
    }

    /** By a member or a supervisor of the group, as long as nothing has been marked. */
    @Transactional
    public DemoView cancel(Long userId, Long demoId) {
        ProjectDemo demo = lockDemo(demoId);
        Long groupId = demo.getGroup().getId();
        if (!access.isActiveMember(userId, groupId)) {
            access.requireAllocatedSupervisor(userId, groupId);
        }
        requireScheduled(demo);
        if (results.existsByDemo_Id(demoId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Marking has begun, so the demo cannot be cancelled");
        }
        demo.cancel();
        demos.save(demo);
        notifyAll(demo, userId, "Project demo cancelled",
                "The demo on " + demo.getScheduledAt().format(WHEN) + " was cancelled.");
        return demoView(demo, userId);
    }

    @Transactional
    public DemoView mark(Long userId, Long demoId, Long testCaseId, MarkRequest req) {
        ProjectDemo demo = lockDemo(demoId);
        AppUser marker = requireMarker(userId, demo);
        requireRunning(demo);
        AcceptanceTestCase testCase = findTestCase(testCaseId);
        if (!testCase.getRequirement().getGroup().getId().equals(demo.getGroup().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That test case belongs to another group");
        }
        String notes = req.notes() == null || req.notes().isBlank() ? null : req.notes().trim();
        if (!req.passed() && notes == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Write down what went wrong for a failed case");
        }
        DemoResult result = results.findByDemo_IdAndTestCase_Id(demoId, testCaseId)
                .orElseGet(() -> new DemoResult(demo, testCase));
        result.mark(req.passed(), notes, marker, now());
        results.saveAndFlush(result);
        return demoView(demo, userId);
    }

    /** Ends the demo: the pass rate is final and every failed case becomes a task of the group. */
    @Transactional
    public DemoView complete(Long userId, Long demoId) {
        ProjectDemo demo = lockDemo(demoId);
        AppUser marker = requireMarker(userId, demo);
        requireRunning(demo);
        Long groupId = demo.getGroup().getId();
        List<DemoResult> marked = results.findByDemo_Id(demoId);
        int total = testCases.findByRequirement_Group_IdOrderByRequirement_NumberAscIdAsc(groupId).size();
        if (marked.size() < total) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Mark every test case first. Still open: " + (total - marked.size()));
        }
        demo.complete(marker, now());
        demos.save(demo);
        List<DemoResult> failed = marked.stream().filter(r -> !r.isPassed()).toList();
        for (DemoResult r : failed) {
            AcceptanceTestCase c = r.getTestCase();
            milestones.addGeneratedTask(groupId, null, "Fix failed test: " + c.getTitle(),
                    "R" + c.getRequirement().getNumber() + " at the " + EvaluationService.label(demo.getPhase())
                            + " demo. " + r.getNotes(),
                    null, null, TaskSource.ACCEPTANCE_TEST, demo.taskRef(c), userId);
        }
        notifyAll(demo, userId, "Project demo completed", "Pass rate: "
                + ProgressCalculator.percent(total - failed.size(), total) + " percent. New tasks for failed cases: "
                + failed.size() + ".");
        return demoView(demo, userId);
    }

    // ---------- rules ----------

    /** A member of an active project group, while no demo is running. Locks the group so changes do not cross. */
    private Access requireEditor(Long userId, Long groupId) {
        Access a = access.requireMember(userId, groupId);
        groups.findByIdForUpdate(groupId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found"));
        access.requireActive(a.group());
        if (a.group().getTrack() != Track.PROJECT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Acceptance tests are for Project groups");
        }
        demos.findFirstByGroup_IdAndStatus(groupId, DemoStatus.SCHEDULED).filter(this::started).ifPresent(d -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The demo has started. Requirements and test cases cannot change until it is completed");
        });
        return a;
    }

    private AcceptanceTestCase requireUntested(Long userId, Long testCaseId) {
        AcceptanceTestCase c = findTestCase(testCaseId);
        requireEditor(userId, c.getRequirement().getGroup().getId());
        if (results.existsByTestCase_Id(testCaseId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This test case already has a demo result and cannot change");
        }
        return c;
    }

    private boolean isMarker(Long userId, ProjectDemo demo) {
        return allocations.existsByGroupIdAndSupervisorIdAndStatus(demo.getGroup().getId(), userId, Allocation.Status.ACTIVE)
                || panels.isOnPanel(userId, demo.getGroup().getId(), demo.getPhase());
    }

    private AppUser requireMarker(Long userId, ProjectDemo demo) {
        if (!isMarker(userId, demo)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the group's supervisor or its evaluation panel can mark the demo");
        }
        return access.requireUser(userId);
    }

    private void requireScheduled(ProjectDemo demo) {
        if (demo.getStatus() != DemoStatus.SCHEDULED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This demo is already " + demo.getStatus().name().toLowerCase(Locale.ENGLISH));
        }
    }

    private void requireRunning(ProjectDemo demo) {
        requireScheduled(demo);
        if (!started(demo)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Marking opens when the demo starts");
        }
    }

    private boolean started(ProjectDemo demo) {
        return !now().isBefore(demo.getScheduledAt());
    }

    // ---------- helpers ----------

    private ProjectDemo lockDemo(Long id) {
        return demos.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Demo not found"));
    }

    private ProjectRequirement findRequirement(Long id) {
        return requirements.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Requirement not found"));
    }

    private AcceptanceTestCase findTestCase(Long id) {
        return testCases.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Test case not found"));
    }

    /** Tells the group and its supervisors, except the person who did it. */
    private void notifyAll(ProjectDemo demo, Long exceptUserId, String title, String message) {
        Long groupId = demo.getGroup().getId();
        members.findByGroupIdAndActiveTrue(groupId).stream().map(m -> m.getMember().getId())
                .filter(id -> !id.equals(exceptUserId))
                .forEach(id -> tell(id, title, message, STUDENT_PAGE));
        allocations.findByGroupIdAndStatus(groupId, Allocation.Status.ACTIVE).stream()
                .map(al -> al.getSupervisor().getId()).distinct()
                .filter(id -> !id.equals(exceptUserId))
                .forEach(id -> tell(id, title, message, FACULTY_PAGE));
    }

    private void tell(Long userId, String title, String message, String link) {
        events.publishEvent(new NotificationRequestedEvent(userId, NotificationType.EVALUATION, title, message, link));
    }

    private static TestCaseView caseView(AcceptanceTestCase c, boolean locked) {
        return new TestCaseView(c.getId(), c.getTitle(), c.getSteps(), c.getExpectedResult(), locked);
    }

    private DemoView demoView(ProjectDemo d, Long viewerId) {
        Long groupId = d.getGroup().getId();
        Map<Long, DemoResult> byCase = results.findByDemo_Id(d.getId()).stream()
                .collect(Collectors.toMap(r -> r.getTestCase().getId(), Function.identity()));
        boolean completed = d.getStatus() == DemoStatus.COMPLETED;
        boolean scheduled = d.getStatus() == DemoStatus.SCHEDULED;
        // A finished demo shows what was tested then, not the cases that were written afterwards.
        List<DemoCaseView> cases = testCases.findByRequirement_Group_IdOrderByRequirement_NumberAscIdAsc(groupId).stream()
                .filter(c -> scheduled || byCase.containsKey(c.getId()))
                .map(c -> {
                    DemoResult r = byCase.get(c.getId());
                    return new DemoCaseView(c.getId(), c.getRequirement().getNumber(), c.getRequirement().getTitle(),
                            c.getTitle(), c.getSteps(), c.getExpectedResult(), r == null ? null : r.isPassed(),
                            r == null ? null : r.getNotes(), r == null ? null : r.getMarkedBy().getFullName());
                }).toList();
        int passed = (int) byCase.values().stream().filter(DemoResult::isPassed).count();
        boolean mayCancel = scheduled && byCase.isEmpty() && (access.isActiveMember(viewerId, groupId)
                || allocations.existsByGroupIdAndSupervisorIdAndStatus(groupId, viewerId, Allocation.Status.ACTIVE));
        ProjectRelease release = d.getRelease();
        return new DemoView(d.getId(), groupId,
                members.findByGroupIdAndActiveTrue(groupId).stream().map(m -> m.getMember().getFullName()).toList(),
                d.getPhase(), release.getTagName(), release.getTitle(), release.getDemoVideoUrl(), d.getScheduledAt(),
                d.getLocation(), d.getStatus(), cases.size(), byCase.size(), passed,
                completed ? ProgressCalculator.percent(passed, cases.size()) : null, d.getCompletedAt(),
                d.getCompletedBy() == null ? null : d.getCompletedBy().getFullName(),
                scheduled && started(d) && isMarker(viewerId, d), mayCancel, cases);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
