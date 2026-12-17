package com.thesismate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import static org.mockito.ArgumentMatchers.any;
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

import com.thesismate.dto.InternshipDtos.EvaluationRequest;
import com.thesismate.dto.InternshipDtos.PortalView;
import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.IndustryEvaluation;
import com.thesismate.model.IndustryLink;
import com.thesismate.model.LogbookEntry;
import com.thesismate.model.PlacementApplication;
import com.thesismate.repository.IndustryEvaluationRepository;
import com.thesismate.repository.LogbookEntryRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IndustryPortalServiceTest {

    private static final String TOKEN = "abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";

    @Mock IndustryLinkService linkService;
    @Mock LogbookEntryRepository entries;
    @Mock IndustryEvaluationRepository evaluations;
    @Mock ApplicationEventPublisher events;

    private InternshipTestData data;
    private PlacementApplication placement;
    private IndustryLink link;
    private IndustryPortalService portal;

    @BeforeEach
    void setUp() {
        data = new InternshipTestData();
        placement = data.placement;
        link = new IndustryLink(placement, "hash", data.supervisor,
                LocalDateTime.of(2026, 12, 10, 9, 0), LocalDateTime.of(2026, 12, 17, 9, 0));
        when(linkService.resolve(TOKEN)).thenReturn(link);
        when(entries.findByPlacementIdOrderByWeekNumberAsc(100L)).thenReturn(List.of());
        when(evaluations.findByPlacementId(100L)).thenReturn(Optional.empty());
        clockAt(LocalDate.of(2026, 12, 11));
    }

    private void clockAt(LocalDate today) {
        ZoneId zone = ZoneId.systemDefault();
        Clock clock = Clock.fixed(today.atTime(10, 0).atZone(zone).toInstant(), zone);
        portal = new IndustryPortalService(linkService, entries, evaluations, events, clock);
    }

    private LogbookEntry submitted(PlacementApplication forPlacement, long id, int week) {
        LogbookEntry entry = new LogbookEntry(forPlacement, week, "Tasks", 40, "Learning",
                LocalDateTime.of(2026, 11, 20, 9, 0));
        ReflectionTestUtils.setField(entry, "id", id);
        return entry;
    }

    private void assertStatus(int expected, Executable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action);
        assertEquals(expected, ex.getStatusCode().value());
    }

    private EvaluationRequest evaluation() {
        return new EvaluationRequest(5, 4, 4, 3, "  Solid work  ");
    }

    // ---- reading ----

    @Test
    void theSupervisorSeesTheInternAndTheWeeks() {
        LogbookEntry week1 = submitted(placement, 501L, 1);
        when(entries.findByPlacementIdOrderByWeekNumberAsc(100L)).thenReturn(List.of(week1));
        PortalView view = portal.view(TOKEN);
        assertEquals("User 1", view.studentName());
        assertEquals("Padma Soft Ltd", view.companyName());
        assertEquals(5, view.weeks().size());
        assertTrue(view.weeks().get(0).canVerify());
        assertFalse(view.weeks().get(1).canVerify());
        assertEquals(LocalDateTime.of(2026, 12, 17, 9, 0), view.linkExpiresAt());
    }

    @Test
    void theEvaluationOpensInTheFinalWeek() {
        assertTrue(portal.view(TOKEN).canEvaluate());
        clockAt(LocalDate.of(2026, 11, 20));
        PortalView early = portal.view(TOKEN);
        assertFalse(early.canEvaluate());
        assertTrue(early.evaluationNote().contains("2026-11-30"));
    }

    // ---- verifying ----

    @Test
    void verifyingLocksTheEntryAndTellsTheIntern() {
        LogbookEntry entry = submitted(placement, 501L, 1);
        when(entries.findById(501L)).thenReturn(Optional.of(entry));
        portal.verify(TOKEN, 501L);
        assertEquals(LogbookEntry.Status.VERIFIED, entry.getStatus());
        assertEquals(link, entry.getVerifiedVia());

        ArgumentCaptor<NotificationRequestedEvent> sent = ArgumentCaptor.forClass(NotificationRequestedEvent.class);
        verify(events).publishEvent(sent.capture());
        assertEquals(1L, sent.getValue().recipientId());
    }

    @Test
    void anEntryOfAnotherPlacementIsNotFound() {
        PlacementApplication other = data.newPlacement(200L, InternshipTestData.START, InternshipTestData.END);
        LogbookEntry foreign = submitted(other, 900L, 1);
        when(entries.findById(900L)).thenReturn(Optional.of(foreign));
        assertStatus(404, () -> portal.verify(TOKEN, 900L));
        assertEquals(LogbookEntry.Status.SUBMITTED, foreign.getStatus());
    }

    @Test
    void anEntryCannotBeVerifiedTwice() {
        LogbookEntry entry = submitted(placement, 501L, 1);
        entry.verify(link, LocalDateTime.of(2026, 12, 10, 12, 0));
        when(entries.findById(501L)).thenReturn(Optional.of(entry));
        assertStatus(409, () -> portal.verify(TOKEN, 501L));
    }

    @Test
    void anInvalidLinkGetsNothing() {
        when(linkService.resolve("bad")).thenThrow(new ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND, "invalid"));
        assertStatus(404, () -> portal.view("bad"));
        assertStatus(404, () -> portal.verify("bad", 501L));
        assertStatus(404, () -> portal.submitEvaluation("bad", evaluation()));
        verify(entries, never()).findById(any(Long.class));
    }

    // ---- evaluating ----

    @Test
    void theEvaluationIsSavedAndTheInternAndSupervisorAreTold() {
        portal.submitEvaluation(TOKEN, evaluation());
        ArgumentCaptor<IndustryEvaluation> saved = ArgumentCaptor.forClass(IndustryEvaluation.class);
        verify(evaluations).save(saved.capture());
        assertEquals(5, saved.getValue().getTechnical());
        assertEquals("Solid work", saved.getValue().getComment());
        assertEquals(link, saved.getValue().getSubmittedVia());
        verify(events, times(2)).publishEvent(any(NotificationRequestedEvent.class));
    }

    @Test
    void theEvaluationCanBeSubmittedOnlyOnce() {
        when(evaluations.existsByPlacementId(100L)).thenReturn(true);
        assertStatus(409, () -> portal.submitEvaluation(TOKEN, evaluation()));
        verify(evaluations, never()).save(any(IndustryEvaluation.class));
    }

    @Test
    void theEvaluationCannotBeSubmittedBeforeTheFinalWeek() {
        clockAt(LocalDate.of(2026, 11, 20));
        assertStatus(409, () -> portal.submitEvaluation(TOKEN, evaluation()));
        verify(evaluations, never()).save(any(IndustryEvaluation.class));
    }
}
