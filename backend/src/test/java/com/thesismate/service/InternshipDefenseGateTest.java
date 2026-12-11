package com.thesismate.service;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.model.PlacementApplication;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.Track;
import com.thesismate.repository.IndustryEvaluationRepository;
import com.thesismate.repository.InternshipPlacementRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InternshipDefenseGateTest {

    @Mock InternshipPlacementRepository placements;
    @Mock IndustryEvaluationRepository evaluations;

    private InternshipTestData data;
    private InternshipDefenseGate gate;

    @BeforeEach
    void setUp() {
        data = new InternshipTestData();
        gate = new InternshipDefenseGate(placements, evaluations);
    }

    @Test
    void anInternWithoutAnEvaluationCannotBeListed() {
        when(placements.findFirstByGroupIdAndStatusOrderByIdDesc(10L, PlacementApplication.Status.APPROVED))
                .thenReturn(Optional.of(data.placement));
        when(evaluations.existsByPlacementId(100L)).thenReturn(false);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> gate.requireReady(data.group));
        assertEquals(409, ex.getStatusCode().value());
    }

    @Test
    void anInternWithAnEvaluationCanBeListed() {
        when(placements.findFirstByGroupIdAndStatusOrderByIdDesc(10L, PlacementApplication.Status.APPROVED))
                .thenReturn(Optional.of(data.placement));
        when(evaluations.existsByPlacementId(100L)).thenReturn(true);
        assertDoesNotThrow(() -> gate.requireReady(data.group));
    }

    @Test
    void anInternGroupWithoutAnApprovedPlacementCannotBeListed() {
        when(placements.findFirstByGroupIdAndStatusOrderByIdDesc(10L, PlacementApplication.Status.APPROVED))
                .thenReturn(Optional.empty());
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () -> gate.requireReady(data.group));
        assertEquals(409, ex.getStatusCode().value());
    }

    @Test
    void otherTracksAreNotAffected() {
        StudentGroup thesis = new StudentGroup(Track.THESIS, "Fall 2026", data.student);
        ReflectionTestUtils.setField(thesis, "id", 11L);
        assertDoesNotThrow(() -> gate.requireReady(thesis));
        verifyNoInteractions(placements, evaluations);
    }
}
