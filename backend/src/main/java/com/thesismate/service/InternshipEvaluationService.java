package com.thesismate.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.InternshipDtos.InternshipSummary;
import com.thesismate.dto.InternshipDtos.WeightsView;
import com.thesismate.model.AppUser;
import com.thesismate.model.EvaluationWeights;
import com.thesismate.model.IndustryEvaluation;
import com.thesismate.model.InternalMark;
import com.thesismate.model.LogbookEntry;
import com.thesismate.model.PlacementApplication;
import com.thesismate.model.Role;
import com.thesismate.repository.IndustryEvaluationRepository;
import com.thesismate.repository.InternalMarkRepository;
import com.thesismate.repository.InternshipPlacementRepository;
import com.thesismate.repository.EvaluationWeightsRepository;
import com.thesismate.repository.LogbookEntryRepository;

/**
 * F22: the internal supervisor's mark, the coordinator's weights and the combined internship mark.
 * Combined mark = (internal mark x internal weight + industry mark x industry weight) / 100, shown only
 * when both parts exist. The weights in force at the time of reading are used.
 */
@Service
public class InternshipEvaluationService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(EvaluationWeights.TOTAL);

    private final InternshipAccess access;
    private final InternshipPlacementRepository placements;
    private final LogbookEntryRepository entries;
    private final IndustryEvaluationRepository evaluations;
    private final InternalMarkRepository marks;
    private final EvaluationWeightsRepository weights;
    private final Clock clock;

    public InternshipEvaluationService(InternshipAccess access, InternshipPlacementRepository placements,
                                       LogbookEntryRepository entries, IndustryEvaluationRepository evaluations,
                                       InternalMarkRepository marks, EvaluationWeightsRepository weights,
                                       Clock clock) {
        this.access = access;
        this.placements = placements;
        this.entries = entries;
        this.evaluations = evaluations;
        this.marks = marks;
        this.weights = weights;
        this.clock = clock;
    }

    // ---- weights (coordinator) ----

    @Transactional(readOnly = true)
    public WeightsView currentWeights() {
        return toView(requireWeights());
    }

    @Transactional
    public WeightsView updateWeights(Long userId, int internalWeight, int industryWeight) {
        AppUser user = access.requireUser(userId);
        if (user.getRole() != Role.COORDINATOR) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the coordinator sets the weights");
        }
        if (internalWeight < 0 || industryWeight < 0 || internalWeight + industryWeight != EvaluationWeights.TOTAL) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The two weights must add up to " + EvaluationWeights.TOTAL);
        }
        EvaluationWeights current = requireWeights();
        current.change(internalWeight, industryWeight, user, LocalDateTime.now(clock));
        return toView(current);
    }

    // ---- internal mark (internal supervisor) ----

    @Transactional
    public InternshipSummary enterMark(Long supervisorId, Long placementId, BigDecimal mark, String comment) {
        AppUser supervisor = access.requireUser(supervisorId);
        PlacementApplication placement = access.approved(placementId);
        if (!access.isInternalSupervisor(supervisor, placement)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the internal supervisor of this placement can enter the mark");
        }
        if (mark == null || mark.compareTo(BigDecimal.ZERO) < 0 || mark.compareTo(HUNDRED) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The mark is 0 to 100");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        InternalMark existing = marks.findByPlacementId(placementId).orElse(null);
        if (existing == null) {
            marks.save(new InternalMark(placement, mark, comment, supervisor, now));
        } else {
            existing.change(mark, comment, supervisor, now);
        }
        return summary(placement, requireWeights(), LocalDate.now(clock));
    }

    // ---- lists ----

    @Transactional(readOnly = true)
    public List<InternshipSummary> forSupervisor(Long supervisorId) {
        EvaluationWeights current = requireWeights();
        LocalDate today = LocalDate.now(clock);
        return placements.findByInternalSupervisorIdAndStatus(supervisorId, PlacementApplication.Status.APPROVED)
                .stream().map(p -> summary(p, current, today)).toList();
    }

    @Transactional(readOnly = true)
    public List<InternshipSummary> forCommittee() {
        EvaluationWeights current = requireWeights();
        LocalDate today = LocalDate.now(clock);
        return placements.findByStatus(PlacementApplication.Status.APPROVED)
                .stream().map(p -> summary(p, current, today)).toList();
    }

    // ---- maths ----

    /** null unless both parts exist. */
    static BigDecimal combine(BigDecimal internal, BigDecimal industry, int internalWeight, int industryWeight) {
        if (internal == null || industry == null) {
            return null;
        }
        return internal.multiply(BigDecimal.valueOf(internalWeight))
                .add(industry.multiply(BigDecimal.valueOf(industryWeight)))
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    private InternshipSummary summary(PlacementApplication placement, EvaluationWeights current, LocalDate today) {
        List<LogbookEntry> list = entries.findByPlacementIdOrderByWeekNumberAsc(placement.getId());
        long verified = list.stream().filter(e -> e.getStatus() == LogbookEntry.Status.VERIFIED).count();
        InternalMark internal = marks.findByPlacementId(placement.getId()).orElse(null);
        IndustryEvaluation industry = evaluations.findByPlacementId(placement.getId()).orElse(null);
        BigDecimal internalMark = internal == null ? null : internal.getMark();
        BigDecimal industryMark = industry == null ? null : industry.mark();
        BigDecimal combined = combine(internalMark, industryMark,
                current.getInternalWeight(), current.getIndustryWeight());

        String note;
        if (combined != null) {
            note = "Combined with " + current.getInternalWeight() + "% internal and "
                    + current.getIndustryWeight() + "% industry";
        } else if (internalMark == null && industryMark == null) {
            note = "Waiting for the internal supervisor's mark and the industry evaluation";
        } else if (internalMark == null) {
            note = "Waiting for the internal supervisor's mark";
        } else {
            note = "Waiting for the industry evaluation";
        }
        return new InternshipSummary(placement.getId(), placement.getGroup().getId(), placement.getStudent().getFullName(),
                placement.getStudent().getStudentId(), placement.getCompany().getName(), placement.getJobRole(),
                placement.getStartDate(), placement.getEndDate(), LogbookService.totalWeeks(placement),
                list.size(), (int) verified, LogbookService.flaggedWeeks(placement, list, today),
                industry != null, internalMark, internal == null ? null : internal.getComment(),
                industryMark, combined, current.getInternalWeight(), current.getIndustryWeight(), note);
    }

    private EvaluationWeights requireWeights() {
        return weights.findById(1)
                .orElseThrow(() -> new IllegalStateException("The evaluation weights row is missing"));
    }

    private WeightsView toView(EvaluationWeights w) {
        return new WeightsView(w.getInternalWeight(), w.getIndustryWeight(),
                w.getUpdatedBy() == null ? null : w.getUpdatedBy().getFullName(), w.getUpdatedAt());
    }
}
