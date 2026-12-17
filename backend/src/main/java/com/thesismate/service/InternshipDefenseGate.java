package com.thesismate.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.model.PlacementApplication;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.Track;
import com.thesismate.repository.IndustryEvaluationRepository;
import com.thesismate.repository.InternshipPlacementRepository;

/**
 * F22: an intern cannot be put on the final defense list until the industry supervisor's evaluation has
 * been received. Groups of the other tracks are not affected.
 */
@Component
public class InternshipDefenseGate implements DefenseEligibility {

    private final InternshipPlacementRepository placements;
    private final IndustryEvaluationRepository evaluations;

    public InternshipDefenseGate(InternshipPlacementRepository placements, IndustryEvaluationRepository evaluations) {
        this.placements = placements;
        this.evaluations = evaluations;
    }

    @Override
    @Transactional(readOnly = true)
    public void requireReady(StudentGroup group) {
        if (group.getTrack() != Track.INTERNSHIP) {
            return;
        }
        PlacementApplication placement = placements
                .findFirstByGroupIdAndStatusOrderByIdDesc(group.getId(), PlacementApplication.Status.APPROVED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "This intern has no approved placement, so the final defense cannot be booked"));
        if (!evaluations.existsByPlacementId(placement.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The industry supervisor's evaluation of this intern has not been received, "
                            + "so the final defense cannot be booked");
        }
    }
}
