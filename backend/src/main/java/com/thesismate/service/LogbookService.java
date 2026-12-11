package com.thesismate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.InternshipDtos.DefenseGate;
import com.thesismate.dto.InternshipDtos.LogbookRequest;
import com.thesismate.dto.InternshipDtos.LogbookView;
import com.thesismate.dto.InternshipDtos.WeekView;
import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.AppUser;
import com.thesismate.model.LogbookEntry;
import com.thesismate.model.LogbookFlagNotice;
import com.thesismate.model.NotificationType;
import com.thesismate.model.PlacementApplication;
import com.thesismate.repository.IndustryEvaluationRepository;
import com.thesismate.repository.InternshipPlacementRepository;
import com.thesismate.repository.LogbookEntryRepository;
import com.thesismate.repository.LogbookFlagNoticeRepository;

/**
 * F22: the weekly logbook. Week 1 starts on the placement start date and every week is seven days
 * (the last one may be shorter). The intern submits one entry per week, can edit it until the industry
 * supervisor verifies it, and a verified entry is locked. A week that ended more than FLAG_GRACE_DAYS ago
 * and is still not verified (or has no entry) is flagged to the internal supervisor.
 */
@Service
public class LogbookService {

    public static final int FLAG_GRACE_DAYS = 7;
    public static final int MAX_HOURS = 80;

    private final InternshipAccess access;
    private final InternshipPlacementRepository placements;
    private final LogbookEntryRepository entries;
    private final LogbookFlagNoticeRepository notices;
    private final IndustryEvaluationRepository evaluations;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public LogbookService(InternshipAccess access, InternshipPlacementRepository placements,
                          LogbookEntryRepository entries, LogbookFlagNoticeRepository notices,
                          IndustryEvaluationRepository evaluations, ApplicationEventPublisher events,
                          Clock clock) {
        this.access = access;
        this.placements = placements;
        this.entries = entries;
        this.notices = notices;
        this.evaluations = evaluations;
        this.events = events;
        this.clock = clock;
    }

    // ---- week maths (static so other F22 services use the same rules) ----

    public static int totalWeeks(PlacementApplication placement) {
        long days = ChronoUnit.DAYS.between(placement.getStartDate(), placement.getEndDate()) + 1;
        return (int) ((days + 6) / 7);
    }

    public static LocalDate weekStart(PlacementApplication placement, int week) {
        return placement.getStartDate().plusDays(7L * (week - 1));
    }

    public static LocalDate weekEnd(PlacementApplication placement, int week) {
        LocalDate end = weekStart(placement, week).plusDays(6);
        return end.isAfter(placement.getEndDate()) ? placement.getEndDate() : end;
    }

    /** UPCOMING (not started), MISSING (no entry yet), SUBMITTED or VERIFIED. */
    public static String stateOf(PlacementApplication placement, int week, LogbookEntry entry, LocalDate today) {
        if (entry != null) {
            return entry.getStatus() == LogbookEntry.Status.VERIFIED ? "VERIFIED" : "SUBMITTED";
        }
        return today.isBefore(weekStart(placement, week)) ? "UPCOMING" : "MISSING";
    }

    public static boolean isFlagged(PlacementApplication placement, int week, LogbookEntry entry, LocalDate today) {
        boolean verified = entry != null && entry.getStatus() == LogbookEntry.Status.VERIFIED;
        return !verified && today.isAfter(weekEnd(placement, week).plusDays(FLAG_GRACE_DAYS));
    }

    public static List<Integer> flaggedWeeks(PlacementApplication placement, List<LogbookEntry> list, LocalDate today) {
        Map<Integer, LogbookEntry> byWeek = byWeek(list);
        List<Integer> flagged = new ArrayList<>();
        for (int week = 1; week <= totalWeeks(placement); week++) {
            if (isFlagged(placement, week, byWeek.get(week), today)) {
                flagged.add(week);
            }
        }
        return flagged;
    }

    public static Map<Integer, LogbookEntry> byWeek(List<LogbookEntry> list) {
        Map<Integer, LogbookEntry> map = new HashMap<>();
        for (LogbookEntry entry : list) {
            map.put(entry.getWeekNumber(), entry);
        }
        return map;
    }

    // ---- intern ----

    @Transactional(readOnly = true)
    public LogbookView myLogbook(Long studentId) {
        PlacementApplication placement = access.internsPlacement(studentId);
        return view(placement, true);
    }

    @Transactional
    public WeekView saveWeek(Long studentId, int weekNumber, LogbookRequest request) {
        PlacementApplication placement = access.internsPlacement(studentId);
        int total = totalWeeks(placement);
        if (weekNumber < 1 || weekNumber > total) {
            throw error(HttpStatus.BAD_REQUEST, "This placement has weeks 1 to " + total);
        }
        LocalDate today = LocalDate.now(clock);
        if (today.isBefore(weekStart(placement, weekNumber))) {
            throw error(HttpStatus.CONFLICT, "Week " + weekNumber + " has not started yet");
        }
        if (request == null || request.tasks() == null || request.tasks().isBlank()
                || request.learning() == null || request.learning().isBlank()) {
            throw error(HttpStatus.BAD_REQUEST, "Describe the tasks you did and what you learned");
        }
        if (request.hours() == null || request.hours() < 1 || request.hours() > MAX_HOURS) {
            throw error(HttpStatus.BAD_REQUEST, "Hours must be between 1 and " + MAX_HOURS);
        }
        String tasks = request.tasks().trim();
        String learning = request.learning().trim();
        LocalDateTime now = LocalDateTime.now(clock);

        LogbookEntry entry = entries.findByPlacementIdAndWeekNumber(placement.getId(), weekNumber).orElse(null);
        if (entry == null) {
            entry = entries.save(new LogbookEntry(placement, weekNumber, tasks, request.hours(), learning, now));
        } else {
            if (entry.getStatus() == LogbookEntry.Status.VERIFIED) {
                throw error(HttpStatus.CONFLICT,
                        "Week " + weekNumber + " is verified by your industry supervisor and is locked");
            }
            entry.update(tasks, request.hours(), learning, now);
        }
        return weekView(placement, weekNumber, entry, today, true);
    }

    // ---- internal supervisor and committee ----

    @Transactional(readOnly = true)
    public LogbookView staffLogbook(Long userId, Long placementId) {
        AppUser user = access.requireUser(userId);
        PlacementApplication placement = access.approved(placementId);
        access.requireStaff(user, placement);
        return view(placement, false);
    }

    // ---- daily flag job ----

    /**
     * Tells the internal supervisor and the intern about weeks that just became flagged. Each week is
     * announced once. Returns how many placements had new flagged weeks.
     */
    @Transactional
    public int notifyFlaggedWeeks() {
        LocalDate today = LocalDate.now(clock);
        LocalDateTime now = LocalDateTime.now(clock);
        int notified = 0;
        for (PlacementApplication placement : placements.findByStatus(PlacementApplication.Status.APPROVED)) {
            List<LogbookEntry> list = entries.findByPlacementIdOrderByWeekNumberAsc(placement.getId());
            List<Integer> fresh = new ArrayList<>();
            for (int week : flaggedWeeks(placement, list, today)) {
                if (!notices.existsByPlacementIdAndWeekNumber(placement.getId(), week)) {
                    notices.save(new LogbookFlagNotice(placement, week, now));
                    fresh.add(week);
                }
            }
            if (fresh.isEmpty()) {
                continue;
            }
            String weeks = describeWeeks(fresh);
            if (placement.getInternalSupervisor() != null) {
                tell(placement.getInternalSupervisor().getId(), "Logbook not verified",
                        placement.getStudent().getFullName() + " has " + weeks
                                + " in the logbook that the industry supervisor has not verified.",
                        "/supervisor/internships");
            }
            tell(placement.getStudent().getId(), "Logbook not verified",
                    "Your logbook " + weeks + " is not verified yet. Ask your industry supervisor to use "
                            + "their verification link, or send a new one.",
                    "/internship/logbook");
            notified++;
        }
        return notified;
    }

    /** week 3 / weeks 3 and 4 / weeks 3, 4 and 6 */
    static String describeWeeks(List<Integer> weeks) {
        if (weeks.size() == 1) {
            return "week " + weeks.get(0);
        }
        StringBuilder text = new StringBuilder("weeks ");
        for (int i = 0; i < weeks.size(); i++) {
            if (i > 0) {
                text.append(i == weeks.size() - 1 ? " and " : ", ");
            }
            text.append(weeks.get(i));
        }
        return text.toString();
    }

    // ---- views ----

    private LogbookView view(PlacementApplication placement, boolean forIntern) {
        LocalDate today = LocalDate.now(clock);
        List<LogbookEntry> list = entries.findByPlacementIdOrderByWeekNumberAsc(placement.getId());
        Map<Integer, LogbookEntry> byWeek = byWeek(list);
        int total = totalWeeks(placement);
        List<WeekView> weeks = new ArrayList<>();
        for (int week = 1; week <= total; week++) {
            weeks.add(weekView(placement, week, byWeek.get(week), today, forIntern));
        }
        boolean received = evaluations.existsByPlacementId(placement.getId());
        DefenseGate gate = new DefenseGate(received, received
                ? "The industry evaluation is received. The internal supervisor can now add the final defense."
                : "The final defense cannot be booked until the industry supervisor's evaluation is received.");
        return new LogbookView(placement.getId(), placement.getStudent().getFullName(),
                placement.getStudent().getStudentId(), placement.getCompany().getName(), placement.getJobRole(),
                placement.getStartDate(), placement.getEndDate(), placement.getIndustrySupervisorName(),
                InternshipAccess.maskEmail(placement.getIndustrySupervisorEmail()), total, weeks, received, gate);
    }

    private WeekView weekView(PlacementApplication placement, int week, LogbookEntry entry, LocalDate today,
                              boolean forIntern) {
        String state = stateOf(placement, week, entry, today);
        boolean editable = forIntern && (state.equals("MISSING") || state.equals("SUBMITTED"));
        return new WeekView(week, weekStart(placement, week), weekEnd(placement, week), state,
                entry == null ? null : entry.getId(), entry == null ? null : entry.getTasks(),
                entry == null ? null : entry.getHours(), entry == null ? null : entry.getLearning(),
                entry == null ? null : entry.getSubmittedAt(), entry == null ? null : entry.getVerifiedAt(),
                isFlagged(placement, week, entry, today), editable);
    }

    private void tell(Long recipientId, String title, String message, String link) {
        events.publishEvent(new NotificationRequestedEvent(
                recipientId, NotificationType.PLACEMENT, title, message, link));
    }

    private ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
