package com.thesismate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.InternshipDtos.LogbookRequest;
import com.thesismate.dto.InternshipDtos.LogbookView;
import com.thesismate.dto.InternshipDtos.WeekView;
import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.IndustryLink;
import com.thesismate.model.LogbookEntry;
import com.thesismate.model.LogbookFlagNotice;
import com.thesismate.model.PlacementApplication;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.IndustryEvaluationRepository;
import com.thesismate.repository.InternshipPlacementRepository;
import com.thesismate.repository.LogbookEntryRepository;
import com.thesismate.repository.LogbookFlagNoticeRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LogbookServiceTest {

    @Mock InternshipPlacementRepository placements;
    @Mock AppUserRepository users;
    @Mock LogbookEntryRepository entries;
    @Mock LogbookFlagNoticeRepository notices;
    @Mock IndustryEvaluationRepository evaluations;
    @Mock ApplicationEventPublisher events;

    private InternshipTestData data;
    private PlacementApplication placement;
    private LogbookService service;

    @BeforeEach
    void setUp() {
        data = new InternshipTestData();
        placement = data.placement;
        when(placements.findFirstByStudentIdAndStatusOrderByIdDesc(1L, PlacementApplication.Status.APPROVED))
                .thenReturn(Optional.of(placement));
        when(placements.findByStatus(PlacementApplication.Status.APPROVED)).thenReturn(List.of(placement));
        when(entries.save(any(LogbookEntry.class))).thenAnswer(i -> i.getArgument(0));
        when(entries.findByPlacementIdOrderByWeekNumberAsc(100L)).thenReturn(List.of());
        when(entries.findByPlacementIdAndWeekNumber(eq(100L), anyInt())).thenReturn(Optional.empty());
        clockAt(LocalDate.of(2026, 12, 11));
    }

    private void clockAt(LocalDate today) {
        ZoneId zone = ZoneId.systemDefault();
        Clock clock = Clock.fixed(today.atTime(10, 0).atZone(zone).toInstant(), zone);
        service = new LogbookService(new InternshipAccess(placements, users), placements, entries, notices,
                evaluations, events, clock);
    }

    private LogbookEntry verifiedEntry(int week) {
        LocalDateTime now = LocalDateTime.of(2026, 11, 20, 9, 0);
        LogbookEntry entry = new LogbookEntry(placement, week, "Tasks", 40, "Learning", now);
        ReflectionTestUtils.setField(entry, "id", 500L + week);
        entry.verify(new IndustryLink(placement, "hash", data.supervisor, now, now.plusDays(7)), now);
        return entry;
    }

    private void assertStatus(int expected, Executable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action);
        assertEquals(expected, ex.getStatusCode().value());
    }

    // ---- week maths ----

    @Test
    void fiveWeekPlacementHasFiveWeeks() {
        assertEquals(5, LogbookService.totalWeeks(placement));
        assertEquals(LocalDate.of(2026, 11, 2), LogbookService.weekStart(placement, 1));
        assertEquals(LocalDate.of(2026, 11, 8), LogbookService.weekEnd(placement, 1));
        assertEquals(LocalDate.of(2026, 12, 6), LogbookService.weekEnd(placement, 5));
    }

    @Test
    void aPartialLastWeekCountsAndIsShorter() {
        PlacementApplication longer = data.newPlacement(101L, InternshipTestData.START, LocalDate.of(2026, 12, 7));
        assertEquals(6, LogbookService.totalWeeks(longer));
        assertEquals(LocalDate.of(2026, 12, 7), LogbookService.weekStart(longer, 6));
        assertEquals(LocalDate.of(2026, 12, 7), LogbookService.weekEnd(longer, 6));
    }

    @Test
    void weeksAreDescribedInPlainWords() {
        assertEquals("week 3", LogbookService.describeWeeks(List.of(3)));
        assertEquals("weeks 3 and 4", LogbookService.describeWeeks(List.of(3, 4)));
        assertEquals("weeks 3, 4 and 6", LogbookService.describeWeeks(List.of(3, 4, 6)));
    }

    // ---- intern writes entries ----

    @Test
    void internSubmitsTheEntryForAWeek() {
        WeekView view = service.saveWeek(1L, 2, new LogbookRequest("  Built the API  ", 40, " Learned Spring "));
        ArgumentCaptor<LogbookEntry> saved = ArgumentCaptor.forClass(LogbookEntry.class);
        verify(entries).save(saved.capture());
        assertEquals(2, saved.getValue().getWeekNumber());
        assertEquals("Built the API", saved.getValue().getTasks());
        assertEquals("Learned Spring", saved.getValue().getLearning());
        assertEquals("SUBMITTED", view.state());
        assertTrue(view.editable());
    }

    @Test
    void internEditsAnEntryThatIsNotVerifiedYet() {
        LogbookEntry existing = new LogbookEntry(placement, 2, "Old", 10, "Old", LocalDateTime.of(2026, 11, 12, 9, 0));
        when(entries.findByPlacementIdAndWeekNumber(100L, 2)).thenReturn(Optional.of(existing));
        service.saveWeek(1L, 2, new LogbookRequest("New tasks", 38, "New learning"));
        assertEquals("New tasks", existing.getTasks());
        assertEquals(38, existing.getHours());
        verify(entries, never()).save(any(LogbookEntry.class));
    }

    @Test
    void aVerifiedEntryIsLocked() {
        when(entries.findByPlacementIdAndWeekNumber(100L, 1)).thenReturn(Optional.of(verifiedEntry(1)));
        assertStatus(409, () -> service.saveWeek(1L, 1, new LogbookRequest("Changed", 40, "Changed")));
    }

    @Test
    void weekMustBeInsideThePlacement() {
        assertStatus(400, () -> service.saveWeek(1L, 0, new LogbookRequest("t", 10, "l")));
        assertStatus(400, () -> service.saveWeek(1L, 6, new LogbookRequest("t", 10, "l")));
    }

    @Test
    void aWeekThatHasNotStartedCannotBeLogged() {
        clockAt(LocalDate.of(2026, 11, 10));
        assertStatus(409, () -> service.saveWeek(1L, 3, new LogbookRequest("t", 10, "l")));
        service.saveWeek(1L, 2, new LogbookRequest("t", 10, "l"));
    }

    @Test
    void hoursMustBeBetweenOneAndEighty() {
        assertStatus(400, () -> service.saveWeek(1L, 1, new LogbookRequest("t", 0, "l")));
        assertStatus(400, () -> service.saveWeek(1L, 1, new LogbookRequest("t", 81, "l")));
    }

    @Test
    void aStudentWithoutAnApprovedPlacementHasNoLogbook() {
        assertStatus(404, () -> service.myLogbook(2L));
    }

    // ---- the logbook view and flags ----

    @Test
    void logbookShowsEveryWeekAndFlagsOldUnverifiedOnes() {
        when(entries.findByPlacementIdOrderByWeekNumberAsc(100L)).thenReturn(List.of(verifiedEntry(1)));
        LogbookView view = service.myLogbook(1L);
        assertEquals(5, view.totalWeeks());
        assertEquals("VERIFIED", view.weeks().get(0).state());
        assertFalse(view.weeks().get(0).flagged());
        assertFalse(view.weeks().get(0).editable());
        assertEquals("MISSING", view.weeks().get(1).state());
        assertTrue(view.weeks().get(1).flagged());
        // week 5 ended on 6 Dec, so the 7 day grace period is still running on 11 Dec
        assertFalse(view.weeks().get(4).flagged());
        assertFalse(view.defenseGate().open());
        assertEquals("k***@padmasoft.test", view.industrySupervisorEmailMasked());
    }

    @Test
    void defenseGateOpensOnceTheEvaluationIsReceived() {
        when(evaluations.existsByPlacementId(100L)).thenReturn(true);
        assertTrue(service.myLogbook(1L).defenseGate().open());
    }

    @Test
    void internalSupervisorAndCommitteeCanReadButAnotherSupervisorCannot() {
        when(placements.findWithPeopleById(100L)).thenReturn(Optional.of(placement));
        when(users.findById(20L)).thenReturn(Optional.of(data.supervisor));
        when(users.findById(21L)).thenReturn(Optional.of(data.otherSupervisor));
        when(users.findById(40L)).thenReturn(Optional.of(data.coordinator));
        assertEquals(5, service.staffLogbook(20L, 100L).totalWeeks());
        assertEquals(5, service.staffLogbook(40L, 100L).totalWeeks());
        assertStatus(403, () -> service.staffLogbook(21L, 100L));
        assertFalse(service.staffLogbook(20L, 100L).weeks().get(1).editable());
    }

    // ---- the daily flag job ----

    @Test
    void flagJobTellsTheSupervisorAndTheInternOncePerWeek() {
        when(entries.findByPlacementIdOrderByWeekNumberAsc(100L)).thenReturn(List.of(verifiedEntry(1)));
        assertEquals(1, service.notifyFlaggedWeeks());

        // weeks 2, 3 and 4 are flagged on 11 Dec: week 4 ended on 29 Nov and its grace period ended on 6 Dec
        verify(notices, times(3)).save(any(LogbookFlagNotice.class));
        ArgumentCaptor<NotificationRequestedEvent> sent = ArgumentCaptor.forClass(NotificationRequestedEvent.class);
        verify(events, times(2)).publishEvent(sent.capture());
        Set<Long> recipients = sent.getAllValues().stream()
                .map(NotificationRequestedEvent::recipientId).collect(Collectors.toSet());
        assertEquals(Set.of(1L, 20L), recipients);
    }

    @Test
    void flagJobDoesNotRepeatAWeekItAlreadyReported() {
        when(notices.existsByPlacementIdAndWeekNumber(eq(100L), anyInt())).thenReturn(true);
        assertEquals(0, service.notifyFlaggedWeeks());
        verify(events, never()).publishEvent(any(Object.class));
    }
}
