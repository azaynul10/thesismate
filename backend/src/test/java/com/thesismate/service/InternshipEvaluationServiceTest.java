package com.thesismate.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.BeanUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.InternshipDtos.InternshipSummary;
import com.thesismate.dto.InternshipDtos.WeightsView;
import com.thesismate.model.EvaluationWeights;
import com.thesismate.model.IndustryEvaluation;
import com.thesismate.model.InternalMark;
import com.thesismate.model.PlacementApplication;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.EvaluationWeightsRepository;
import com.thesismate.repository.IndustryEvaluationRepository;
import com.thesismate.repository.InternalMarkRepository;
import com.thesismate.repository.InternshipPlacementRepository;
import com.thesismate.repository.LogbookEntryRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InternshipEvaluationServiceTest {

    @Mock InternshipPlacementRepository placements;
    @Mock AppUserRepository users;
    @Mock LogbookEntryRepository entries;
    @Mock IndustryEvaluationRepository evaluations;
    @Mock InternalMarkRepository marks;
    @Mock EvaluationWeightsRepository weights;

    private InternshipTestData data;
    private PlacementApplication placement;
    private EvaluationWeights current;
    private InternshipEvaluationService service;

    @BeforeEach
    void setUp() {
        data = new InternshipTestData();
        placement = data.placement;
        ZoneId zone = ZoneId.systemDefault();
        Clock clock = Clock.fixed(LocalDate.of(2026, 12, 11).atTime(10, 0).atZone(zone).toInstant(), zone);
        service = new InternshipEvaluationService(new InternshipAccess(placements, users), placements, entries,
                evaluations, marks, weights, clock);

        current = BeanUtils.instantiateClass(EvaluationWeights.class);
        current.change(50, 50, data.coordinator, LocalDateTime.of(2026, 12, 1, 9, 0));
        when(weights.findById(1)).thenReturn(Optional.of(current));
        when(placements.findWithPeopleById(100L)).thenReturn(Optional.of(placement));
        when(placements.findByInternalSupervisorIdAndStatus(20L, PlacementApplication.Status.APPROVED))
                .thenReturn(List.of(placement));
        when(placements.findByStatus(PlacementApplication.Status.APPROVED)).thenReturn(List.of(placement));
        when(users.findById(20L)).thenReturn(Optional.of(data.supervisor));
        when(users.findById(21L)).thenReturn(Optional.of(data.otherSupervisor));
        when(users.findById(40L)).thenReturn(Optional.of(data.coordinator));
        when(entries.findByPlacementIdOrderByWeekNumberAsc(100L)).thenReturn(List.of());
        when(marks.save(any(InternalMark.class))).thenAnswer(i -> i.getArgument(0));
    }

    private void assertStatus(int expected, Executable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action);
        assertEquals(expected, ex.getStatusCode().value());
    }

    private IndustryEvaluation industry(int a, int b, int c, int d) {
        return new IndustryEvaluation(placement, a, b, c, d, null, null, LocalDateTime.of(2026, 12, 10, 9, 0));
    }

    private BigDecimal d(String value) {
        return new BigDecimal(value);
    }

    // ---- the maths ----

    @Test
    void industryMarkIsTheAverageRatingAsAPercentage() {
        assertEquals(d("100.00"), industry(5, 5, 5, 5).mark());
        assertEquals(d("80.00"), industry(5, 4, 4, 3).mark());
        assertEquals(d("20.00"), industry(1, 1, 1, 1).mark());
    }

    @Test
    void combinedMarkUsesTheWeights() {
        assertEquals(d("70.00"), InternshipEvaluationService.combine(d("80"), d("60"), 50, 50));
        assertEquals(d("74.00"), InternshipEvaluationService.combine(d("80"), d("60"), 70, 30));
        assertEquals(d("60.00"), InternshipEvaluationService.combine(d("80"), d("60"), 0, 100));
    }

    @Test
    void combinedMarkNeedsBothParts() {
        assertNull(InternshipEvaluationService.combine(null, d("60"), 50, 50));
        assertNull(InternshipEvaluationService.combine(d("80"), null, 50, 50));
    }

    // ---- weights ----

    @Test
    void coordinatorChangesTheWeights() {
        WeightsView view = service.updateWeights(40L, 70, 30);
        assertEquals(70, view.internalWeight());
        assertEquals(30, view.industryWeight());
        assertEquals(70, current.getInternalWeight());
    }

    @Test
    void weightsMustAddUpToOneHundred() {
        assertStatus(400, () -> service.updateWeights(40L, 60, 60));
        assertStatus(400, () -> service.updateWeights(40L, -10, 110));
        assertEquals(50, current.getInternalWeight());
    }

    @Test
    void onlyTheCoordinatorSetsTheWeights() {
        assertStatus(403, () -> service.updateWeights(20L, 70, 30));
        assertEquals(50, current.getInternalWeight());
    }

    // ---- internal mark ----

    @Test
    void internalSupervisorEntersTheMark() {
        InternshipSummary summary = service.enterMark(20L, 100L, d("80"), "  Good  ");
        ArgumentCaptor<InternalMark> saved = ArgumentCaptor.forClass(InternalMark.class);
        verify(marks).save(saved.capture());
        assertEquals(d("80.00"), saved.getValue().getMark());
        assertEquals("Good", saved.getValue().getComment());
        assertEquals(placement.getId(), summary.placementId());
    }

    @Test
    void theMarkCanBeCorrected() {
        InternalMark existing = new InternalMark(placement, d("70"), null, data.supervisor,
                LocalDateTime.of(2026, 12, 5, 9, 0));
        when(marks.findByPlacementId(100L)).thenReturn(Optional.of(existing));
        service.enterMark(20L, 100L, d("85.5"), null);
        assertEquals(d("85.50"), existing.getMark());
        verify(marks, never()).save(any(InternalMark.class));
    }

    @Test
    void onlyTheInternalSupervisorEntersTheMarkAndItStaysInRange() {
        assertStatus(403, () -> service.enterMark(21L, 100L, d("80"), null));
        assertStatus(400, () -> service.enterMark(20L, 100L, d("101"), null));
        assertStatus(400, () -> service.enterMark(20L, 100L, d("-1"), null));
        assertStatus(400, () -> service.enterMark(20L, 100L, null, null));
        verify(marks, never()).save(any(InternalMark.class));
    }

    // ---- summaries ----

    @Test
    void summaryWaitsForBothPartsThenCombines() {
        InternshipSummary waiting = service.forSupervisor(20L).get(0);
        assertNull(waiting.combinedMark());
        assertEquals("Waiting for the internal supervisor's mark and the industry evaluation", waiting.markNote());
        assertEquals(5, waiting.totalWeeks());

        InternalMark mark = new InternalMark(placement, d("80"), "Good", data.supervisor,
                LocalDateTime.of(2026, 12, 5, 9, 0));
        when(marks.findByPlacementId(100L)).thenReturn(Optional.of(mark));
        InternshipSummary half = service.forSupervisor(20L).get(0);
        assertEquals("Waiting for the industry evaluation", half.markNote());

        when(evaluations.findByPlacementId(100L)).thenReturn(Optional.of(industry(5, 4, 4, 3)));
        InternshipSummary done = service.forCommittee().get(0);
        assertEquals(d("80.00"), done.industryMark());
        assertEquals(d("80.00"), done.combinedMark());
        assertEquals(true, done.evaluationReceived());
        assertEquals("Combined with 50% internal and 50% industry", done.markNote());
    }

    @Test
    void summaryListsTheFlaggedWeeks() {
        // 11 Dec: weeks 1 to 4 are past their grace period, week 5 is not
        assertEquals(List.of(1, 2, 3, 4), service.forSupervisor(20L).get(0).flaggedWeeks());
    }
}
