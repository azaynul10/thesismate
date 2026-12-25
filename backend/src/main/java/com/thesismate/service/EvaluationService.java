package com.thesismate.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.EvaluationDtos.AssignmentView;
import com.thesismate.dto.EvaluationDtos.CoordinatorEvaluationView;
import com.thesismate.dto.EvaluationDtos.CreatePanelRequest;
import com.thesismate.dto.EvaluationDtos.CriterionResult;
import com.thesismate.dto.EvaluationDtos.EvaluatorOption;
import com.thesismate.dto.EvaluationDtos.EvaluatorStatus;
import com.thesismate.dto.EvaluationDtos.GroupEvaluationView;
import com.thesismate.dto.EvaluationDtos.GroupOption;
import com.thesismate.dto.EvaluationDtos.GroupView;
import com.thesismate.dto.EvaluationDtos.PanelView;
import com.thesismate.dto.EvaluationDtos.ResultView;
import com.thesismate.dto.EvaluationDtos.SubmitScoresRequest;
import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.EvaluationOutcome;
import com.thesismate.model.EvaluationPanel;
import com.thesismate.model.NotificationType;
import com.thesismate.model.PanelEvaluator;
import com.thesismate.model.Phase;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.EvaluationPanelRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.service.EvaluationRubrics.Criterion;

/**
 * F19: phase evaluation panels.
 * <ul>
 *   <li>The coordinator gives a group {@link #MIN_EVALUATORS} to {@link #MAX_EVALUATORS} evaluators for its next
 *       phase. The group's own supervisors cannot be on the panel.</li>
 *   <li>Phases go in order. A phase that was not passed is evaluated again as a new attempt.
 *       The final defense also needs the group on the F13 defense list and the F22 internship evaluation.</li>
 *   <li>Every evaluator scores alone with the rubric of the group's track. A submitted sheet is locked, and
 *       nobody (the coordinator included) sees a score before the last evaluator has submitted.</li>
 *   <li>The last submission releases the result. When the convinced evaluators are not a majority the phase is
 *       INCOMPLETE, whatever the score. Otherwise Pre-Thesis 1 and 2 need an average of
 *       {@link #PASS_PERCENT} percent for promotion, and the final is COMPLETED, which ends the supervision (F7).</li>
 * </ul>
 */
@Service
public class EvaluationService {

    static final int PASS_PERCENT = 60;
    static final int MIN_EVALUATORS = 2;
    static final int MAX_EVALUATORS = 5;
    private static final Set<Role> EVALUATOR_ROLES = EnumSet.of(Role.EVALUATOR, Role.SUPERVISOR, Role.CHAIRPERSON);

    /** What a group can be evaluated for now. phase is null when there is nothing; note says why. */
    record NextStep(Phase phase, int attempt, String note) {
    }

    private final EvaluationPanelRepository panels;
    private final StudentGroupRepository groups;
    private final GroupMemberRepository members;
    private final AllocationRepository allocations;
    private final GroupAccessService access;
    private final DefenseEligibility defenseEligibility;
    private final SupervisionCompletionService completion;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public EvaluationService(EvaluationPanelRepository panels, StudentGroupRepository groups,
                             GroupMemberRepository members, AllocationRepository allocations,
                             GroupAccessService access, DefenseEligibility defenseEligibility,
                             SupervisionCompletionService completion, ApplicationEventPublisher events, Clock clock) {
        this.panels = panels;
        this.groups = groups;
        this.members = members;
        this.allocations = allocations;
        this.access = access;
        this.defenseEligibility = defenseEligibility;
        this.completion = completion;
        this.events = events;
        this.clock = clock;
    }

    // ---------- coordinator ----------

    @Transactional(readOnly = true)
    public CoordinatorEvaluationView coordinatorView() {
        List<EvaluationPanel> all = panels.findAllByOrderByCreatedAtDescIdDesc();
        Map<Long, List<EvaluationPanel>> byGroup = all.stream().collect(Collectors.groupingBy(p -> p.getGroup().getId()));
        List<GroupOption> options = panels.findGroups(StudentGroup.Status.ACTIVE).stream().map(g -> {
            NextStep next = nextStep(g, byGroup.getOrDefault(g.getId(), List.of()));
            return new GroupOption(groupView(g), next.phase(), next.attempt(), next.note(), supervisorIds(g.getId()));
        }).toList();
        List<EvaluatorOption> people = panels.findUsers(EVALUATOR_ROLES).stream()
                .map(u -> new EvaluatorOption(u.getId(), u.getFullName(), u.getRole())).toList();
        return new CoordinatorEvaluationView(MIN_EVALUATORS, MAX_EVALUATORS, options, people,
                all.stream().map(this::panelView).toList());
    }

    @Transactional
    public PanelView createPanel(Long coordinatorId, CreatePanelRequest req) {
        AppUser coordinator = access.requireUser(coordinatorId);
        // Locked, so two coordinators cannot open two panels for the same group.
        StudentGroup group = groups.findByIdForUpdate(req.groupId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found"));
        access.requireActive(group);
        NextStep next = nextStep(group, panels.findByGroup_IdInOrderByCreatedAtDescIdDesc(List.of(group.getId())));
        if (next.phase() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, next.note());
        }
        if (next.phase() != req.phase()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The next phase to evaluate for this group is " + label(next.phase()));
        }
        if (next.phase() == Phase.FINAL) {
            defenseEligibility.requireReady(group); // F22: internship groups need the industry evaluation
        }
        EvaluationPanel panel = new EvaluationPanel(group, next.phase(), next.attempt(), coordinator, now());
        for (AppUser evaluator : requireEvaluators(group, req.evaluatorIds())) {
            panel.getEvaluators().add(new PanelEvaluator(panel, evaluator));
        }
        EvaluationPanel saved = panels.saveAndFlush(panel);
        saved.getEvaluators().forEach(e -> notifyAssigned(saved, e.getEvaluator()));
        return panelView(saved);
    }

    /** Changes who is on an open panel. Evaluators who already submitted stay. */
    @Transactional
    public PanelView changeEvaluators(Long panelId, List<Long> evaluatorIds) {
        EvaluationPanel panel = lockPanel(panelId);
        requireOpen(panel);
        List<AppUser> wanted = requireEvaluators(panel.getGroup(), evaluatorIds);
        Set<Long> wantedIds = wanted.stream().map(AppUser::getId).collect(Collectors.toSet());
        for (PanelEvaluator e : panel.getEvaluators()) {
            if (e.isSubmitted() && !wantedIds.contains(e.getEvaluator().getId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        e.getEvaluator().getFullName() + " has already submitted scores and cannot be removed");
            }
        }
        panel.getEvaluators().removeIf(e -> !wantedIds.contains(e.getEvaluator().getId()));
        Set<Long> present = panel.getEvaluators().stream().map(e -> e.getEvaluator().getId()).collect(Collectors.toSet());
        for (AppUser u : wanted) {
            if (!present.contains(u.getId())) {
                panel.getEvaluators().add(new PanelEvaluator(panel, u));
                notifyAssigned(panel, u);
            }
        }
        releaseWhenComplete(panel); // removing the last missing evaluator completes the panel
        return panelView(panels.saveAndFlush(panel));
    }

    // ---------- evaluator ----------

    @Transactional(readOnly = true)
    public List<AssignmentView> assignmentsOf(Long userId) {
        return panels.findByEvaluator(userId).stream().map(p -> assignmentView(p, sheetOf(p, userId))).toList();
    }

    /** Hands in one evaluator's sheet. It is final; the last one releases the result. */
    @Transactional
    public AssignmentView submit(Long userId, Long panelId, SubmitScoresRequest req) {
        EvaluationPanel panel = lockPanel(panelId);
        PanelEvaluator sheet = sheetOf(panel, userId);
        if (sheet.isSubmitted()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You have already submitted your scores. They are locked");
        }
        requireOpen(panel);
        requireRubric(panel, req.points());
        String comment = req.comment() == null || req.comment().isBlank() ? null : req.comment().trim();
        if (!req.convinced() && comment == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Explain in the comment why you are not convinced");
        }
        sheet.submit(req.points(), req.convinced(), comment, now());
        releaseWhenComplete(panel);
        return assignmentView(panels.saveAndFlush(panel), sheet);
    }

    // ---------- group and supervisors ----------

    /** Members, the coordinator, and present or past supervisors of the group. */
    @Transactional(readOnly = true)
    public List<GroupEvaluationView> groupResults(Long userId, Long groupId) {
        // Releasing the final result ends the supervision, so a supervisor must keep access after that.
        boolean everSupervised = allocations.findByGroupIdInOrderByCreatedAtDesc(List.of(groupId)).stream()
                .anyMatch(a -> a.getSupervisor().getId().equals(userId));
        if (!everSupervised) {
            access.requireReadAccess(userId, groupId);
        }
        return resultsOf(List.of(groupId));
    }

    @Transactional(readOnly = true)
    public List<GroupEvaluationView> supervisedResults(Long supervisorId) {
        Set<Long> ids = new LinkedHashSet<>();
        for (Allocation.Status status : List.of(Allocation.Status.ACTIVE, Allocation.Status.COMPLETED)) {
            allocations.findBySupervisorIdAndStatus(supervisorId, status).forEach(a -> ids.add(a.getGroup().getId()));
        }
        return ids.isEmpty() ? List.of() : resultsOf(ids);
    }

    private List<GroupEvaluationView> resultsOf(java.util.Collection<Long> groupIds) {
        return panels.findByGroup_IdInOrderByCreatedAtDescIdDesc(groupIds).stream()
                .map(p -> new GroupEvaluationView(p.getId(), groupView(p.getGroup()), p.getPhase(), p.getAttempt(),
                        submittedCount(p), p.getEvaluators().size(), resultView(p)))
                .toList();
    }

    // ---------- rules ----------

    /** Walks the phases in order and stops at the first one the group has not passed. */
    NextStep nextStep(StudentGroup group, List<EvaluationPanel> ofGroup) {
        for (Phase phase : Phase.values()) {
            EvaluationPanel latest = ofGroup.stream().filter(p -> p.getPhase() == phase)
                    .max(java.util.Comparator.comparingInt(EvaluationPanel::getAttempt)).orElse(null);
            if (latest != null && !latest.isReleased()) {
                return new NextStep(null, 0, "The " + label(phase) + " panel of this group is still scoring");
            }
            if (latest != null && latest.getOutcome().passed()) {
                continue;
            }
            if (phase == Phase.FINAL && !panels.onDefenseList(group.getId())) {
                return new NextStep(null, 0, "The supervisor has not put this group on the final defense list yet");
            }
            return new NextStep(phase, latest == null ? 1 : latest.getAttempt() + 1, null);
        }
        return new NextStep(null, 0, "This group has completed every phase");
    }

    /** The result of a complete panel. */
    static EvaluationOutcome decide(Phase phase, List<PanelEvaluator> sheets) {
        long convinced = sheets.stream().filter(s -> Boolean.TRUE.equals(s.getConvinced())).count();
        if (convinced * 2 <= sheets.size()) {
            return EvaluationOutcome.INCOMPLETE;
        }
        if (phase == Phase.FINAL) {
            return EvaluationOutcome.COMPLETED;
        }
        // compared without rounding, so 59.99 is never promoted
        int sum = sheets.stream().mapToInt(PanelEvaluator::total).sum();
        return sum >= PASS_PERCENT * sheets.size() ? EvaluationOutcome.PROMOTED : EvaluationOutcome.NOT_PROMOTED;
    }

    private void releaseWhenComplete(EvaluationPanel panel) {
        if (panel.isReleased() || !panel.allSubmitted()) {
            return;
        }
        List<PanelEvaluator> sheets = panel.getEvaluators();
        EvaluationOutcome outcome = decide(panel.getPhase(), sheets);
        panel.release(outcome, average(sheets.stream().mapToInt(PanelEvaluator::total).sum(), sheets.size()), now());

        Long groupId = panel.getGroup().getId();
        String title = label(panel.getPhase()) + " result released";
        String text = "Result: " + label(outcome) + ", " + panel.getAveragePercent().stripTrailingZeros().toPlainString()
                + " percent.";
        members.findByGroupIdAndActiveTrue(groupId)
                .forEach(m -> tell(m.getMember().getId(), title, text, "/evaluation"));
        supervisorIds(groupId).forEach(id -> tell(id, title, text, "/evaluations"));
        tell(panel.getCreatedBy().getId(), title, text, "/coordinator/evaluation-panels");
        if (outcome == EvaluationOutcome.COMPLETED) {
            completion.completeSupervision(groupId);
        }
    }

    private List<AppUser> requireEvaluators(StudentGroup group, List<Long> ids) {
        Set<Long> unique = new LinkedHashSet<>(ids);
        if (unique.size() < MIN_EVALUATORS || unique.size() > MAX_EVALUATORS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A panel has " + MIN_EVALUATORS + " to " + MAX_EVALUATORS + " different evaluators");
        }
        List<Long> own = supervisorIds(group.getId());
        return unique.stream().map(id -> {
            AppUser user = access.requireUser(id);
            if (!EVALUATOR_ROLES.contains(user.getRole())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, user.getFullName() + " cannot be an evaluator");
            }
            if (own.contains(id)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        user.getFullName() + " supervises this group and cannot evaluate it");
            }
            return user;
        }).toList();
    }

    private void requireRubric(EvaluationPanel panel, Map<String, Integer> points) {
        List<Criterion> rubric = EvaluationRubrics.forTrack(panel.getGroup().getTrack());
        Set<String> keys = rubric.stream().map(Criterion::key).collect(Collectors.toSet());
        if (!points.keySet().equals(keys)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Score every criterion of the rubric");
        }
        for (Criterion c : rubric) {
            Integer value = points.get(c.key());
            if (value == null || value < 0 || value > c.maxPoints()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        c.label() + " takes 0 to " + c.maxPoints() + " points");
            }
        }
    }

    private void requireOpen(EvaluationPanel panel) {
        if (panel.isReleased()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The result of this panel is already released");
        }
    }

    // ---------- helpers ----------

    private EvaluationPanel lockPanel(Long id) {
        return panels.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Panel not found"));
    }

    private PanelEvaluator sheetOf(EvaluationPanel panel, Long userId) {
        return panel.getEvaluators().stream().filter(e -> e.getEvaluator().getId().equals(userId)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not on this panel"));
    }

    private List<Long> supervisorIds(Long groupId) {
        return allocations.findByGroupIdAndStatus(groupId, Allocation.Status.ACTIVE).stream()
                .map(a -> a.getSupervisor().getId()).distinct().toList();
    }

    private void notifyAssigned(EvaluationPanel panel, AppUser evaluator) {
        tell(evaluator.getId(), "You are on an evaluation panel",
                "Score group " + panel.getGroup().getId() + " for " + label(panel.getPhase()) + ".", "/evaluations");
    }

    private void tell(Long userId, String title, String message, String link) {
        events.publishEvent(new NotificationRequestedEvent(userId, NotificationType.EVALUATION, title, message, link));
    }

    private static BigDecimal average(int sum, int count) {
        return BigDecimal.valueOf(sum).divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP);
    }

    static String label(Phase phase) {
        return switch (phase) {
            case PRE_THESIS_1 -> "Pre-Thesis 1";
            case PRE_THESIS_2 -> "Pre-Thesis 2";
            case FINAL -> "Final Defense";
        };
    }

    private static String label(EvaluationOutcome outcome) {
        return switch (outcome) {
            case PROMOTED -> "promoted";
            case NOT_PROMOTED -> "not promoted";
            case INCOMPLETE -> "incomplete";
            case COMPLETED -> "completed";
        };
    }

    // ---------- views ----------

    private static int submittedCount(EvaluationPanel p) {
        return (int) p.getEvaluators().stream().filter(PanelEvaluator::isSubmitted).count();
    }

    private GroupView groupView(StudentGroup g) {
        return new GroupView(g.getId(), g.getTrack(), g.getSemester(),
                members.findByGroupIdAndActiveTrue(g.getId()).stream().map(m -> m.getMember().getFullName()).toList());
    }

    private PanelView panelView(EvaluationPanel p) {
        boolean released = p.isReleased();
        List<EvaluatorStatus> people = p.getEvaluators().stream()
                .map(e -> new EvaluatorStatus(e.getEvaluator().getId(), e.getEvaluator().getFullName(), e.isSubmitted(),
                        released ? e.total() : null, released ? e.getConvinced() : null))
                .toList();
        return new PanelView(p.getId(), groupView(p.getGroup()), p.getPhase(), p.getAttempt(), p.getCreatedAt(),
                people, resultView(p));
    }

    private AssignmentView assignmentView(EvaluationPanel p, PanelEvaluator mine) {
        return new AssignmentView(p.getId(), groupView(p.getGroup()), p.getPhase(), p.getAttempt(),
                EvaluationRubrics.forTrack(p.getGroup().getTrack()), mine.isSubmitted(),
                mine.isSubmitted() ? Map.copyOf(mine.getScores()) : null, mine.getConvinced(), mine.getComment(),
                submittedCount(p), p.getEvaluators().size(), resultView(p));
    }

    private ResultView resultView(EvaluationPanel p) {
        if (!p.isReleased()) {
            return null;
        }
        List<PanelEvaluator> sheets = p.getEvaluators();
        List<CriterionResult> criteria = EvaluationRubrics.forTrack(p.getGroup().getTrack()).stream()
                .map(c -> new CriterionResult(c.key(), c.label(), c.maxPoints(),
                        average(sheets.stream().mapToInt(s -> s.getScores().getOrDefault(c.key(), 0)).sum(), sheets.size())))
                .toList();
        List<String> comments = sheets.stream().map(PanelEvaluator::getComment).filter(c -> c != null).toList();
        return new ResultView(p.getOutcome(), p.getAveragePercent(), p.getReleasedAt(), criteria, comments);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
