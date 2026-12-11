package com.thesismate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.InternshipDtos.EvaluationRequest;
import com.thesismate.dto.InternshipDtos.PortalView;
import com.thesismate.dto.InternshipDtos.PortalWeek;
import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.IndustryEvaluation;
import com.thesismate.model.IndustryLink;
import com.thesismate.model.LogbookEntry;
import com.thesismate.model.NotificationType;
import com.thesismate.model.PlacementApplication;
import com.thesismate.repository.IndustryEvaluationRepository;
import com.thesismate.repository.LogbookEntryRepository;

/**
 * F22: what the industry supervisor can do with a secure link and no account: read the intern's logbook,
 * verify entries (which locks them) and, from the start of the final placement week, submit the evaluation.
 * Every call goes through IndustryLinkService.resolve, so an unknown, revoked or expired link gets nothing.
 */
@Service
public class IndustryPortalService {

    private final IndustryLinkService linkService;
    private final LogbookEntryRepository entries;
    private final IndustryEvaluationRepository evaluations;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public IndustryPortalService(IndustryLinkService linkService, LogbookEntryRepository entries,
                                 IndustryEvaluationRepository evaluations, ApplicationEventPublisher events,
                                 Clock clock) {
        this.linkService = linkService;
        this.entries = entries;
        this.evaluations = evaluations;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public PortalView view(String token) {
        return build(linkService.resolve(token));
    }

    @Transactional
    public PortalView verify(String token, Long entryId) {
        IndustryLink link = linkService.resolve(token);
        PlacementApplication placement = link.getPlacement();
        // An entry of another placement is reported as not found, so ids cannot be probed.
        LogbookEntry entry = entries.findById(entryId)
                .filter(e -> e.getPlacement().getId().equals(placement.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Entry not found"));
        if (entry.getStatus() == LogbookEntry.Status.VERIFIED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This entry is already verified");
        }
        entry.verify(link, LocalDateTime.now(clock));
        events.publishEvent(new NotificationRequestedEvent(placement.getStudent().getId(),
                NotificationType.PLACEMENT, "Logbook week " + entry.getWeekNumber() + " verified",
                placement.getIndustrySupervisorName() + " verified week " + entry.getWeekNumber()
                        + " of your logbook. It is now locked.",
                "/internship/logbook"));
        return build(link);
    }

    @Transactional
    public PortalView submitEvaluation(String token, EvaluationRequest request) {
        IndustryLink link = linkService.resolve(token);
        PlacementApplication placement = link.getPlacement();
        if (evaluations.existsByPlacementId(placement.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The evaluation was already submitted");
        }
        LocalDate today = LocalDate.now(clock);
        if (today.isBefore(evaluationOpens(placement))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The evaluation form opens on " + evaluationOpens(placement));
        }
        evaluations.save(new IndustryEvaluation(placement, request.technical(), request.communication(),
                request.professionalism(), request.initiative(), request.comment(), link,
                LocalDateTime.now(clock)));

        String message = placement.getIndustrySupervisorName() + " submitted the industry evaluation for "
                + placement.getStudent().getFullName() + ".";
        tell(placement.getStudent().getId(), message, "/internship/logbook");
        if (placement.getInternalSupervisor() != null) {
            tell(placement.getInternalSupervisor().getId(), message, "/supervisor/internships");
        }
        return build(link);
    }

    /** The evaluation opens when the final placement week starts. */
    static LocalDate evaluationOpens(PlacementApplication placement) {
        return LogbookService.weekStart(placement, LogbookService.totalWeeks(placement));
    }

    private PortalView build(IndustryLink link) {
        PlacementApplication placement = link.getPlacement();
        LocalDate today = LocalDate.now(clock);
        Map<Integer, LogbookEntry> byWeek = LogbookService.byWeek(
                entries.findByPlacementIdOrderByWeekNumberAsc(placement.getId()));
        List<PortalWeek> weeks = new ArrayList<>();
        for (int week = 1; week <= LogbookService.totalWeeks(placement); week++) {
            LogbookEntry entry = byWeek.get(week);
            String state = LogbookService.stateOf(placement, week, entry, today);
            weeks.add(new PortalWeek(week, LogbookService.weekStart(placement, week),
                    LogbookService.weekEnd(placement, week), state,
                    entry == null ? null : entry.getId(), entry == null ? null : entry.getTasks(),
                    entry == null ? null : entry.getHours(), entry == null ? null : entry.getLearning(),
                    entry == null ? null : entry.getSubmittedAt(), entry == null ? null : entry.getVerifiedAt(),
                    state.equals("SUBMITTED")));
        }
        IndustryEvaluation evaluation = evaluations.findByPlacementId(placement.getId()).orElse(null);
        boolean received = evaluation != null;
        boolean canEvaluate = !received && !today.isBefore(evaluationOpens(placement));
        String note = received ? "Thank you. Your evaluation was received."
                : canEvaluate ? "You can submit the final evaluation now."
                : "The evaluation form opens on " + evaluationOpens(placement) + ", the first day of the final week.";
        return new PortalView(placement.getStudent().getFullName(), placement.getCompany().getName(),
                placement.getJobRole(), placement.getStartDate(), placement.getEndDate(),
                placement.getIndustrySupervisorName(), link.getExpiresAt(), weeks, received,
                received ? evaluation.getSubmittedAt() : null, canEvaluate, note);
    }

    private void tell(Long recipientId, String message, String link) {
        events.publishEvent(new NotificationRequestedEvent(recipientId, NotificationType.EVALUATION,
                "Industry evaluation received", message, link));
    }
}
