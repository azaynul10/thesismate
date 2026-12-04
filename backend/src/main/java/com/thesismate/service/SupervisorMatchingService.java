package com.thesismate.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.MatchResultView;
import com.thesismate.dto.SupervisorMatchView;
import com.thesismate.dto.SupervisorMatchView.ScorePart;
import com.thesismate.model.Allocation;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorCapacity;
import com.thesismate.model.SupervisorProfile;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.SupervisionRequestRepository;
import com.thesismate.repository.SupervisorCapacityRepository;
import com.thesismate.repository.SupervisorProfileRepository;

/**
 * F3: rule-based (not AI) ranking of eligible supervisors for one group.
 *
 * score (0-100) = 50% interest match + 30% free capacity + 20% low workload
 *   interest match = group interests found in the supervisor's research areas / group interests
 *   free capacity  = remaining slots / capacity for the group's semester (from F1)
 *   low workload   = 1 / (1 + pending requests waiting for that supervisor)
 *
 * Excluded before scoring: supervisors who do not take the group's track, have no free slot,
 * or already supervise this group.
 */
@Service
public class SupervisorMatchingService {

    public static final double INTEREST_WEIGHT = 0.5;
    public static final double CAPACITY_WEIGHT = 0.3;
    public static final double WORKLOAD_WEIGHT = 0.2;
    public static final String FORMULA =
            "score = 50% interest match + 30% free capacity + 20% low workload (rule-based, no AI)";
    static final int MAX_INTERESTS = 10;
    static final int MAX_INTEREST_LENGTH = 120;

    private final GroupAccessService access;
    private final SupervisorProfileRepository profiles;
    private final SupervisorCapacityRepository capacities;
    private final AllocationCountProvider allocationCounts;
    private final AllocationRepository allocations;
    private final SupervisionRequestRepository requests;

    public SupervisorMatchingService(GroupAccessService access, SupervisorProfileRepository profiles,
                                     SupervisorCapacityRepository capacities,
                                     AllocationCountProvider allocationCounts,
                                     AllocationRepository allocations, SupervisionRequestRepository requests) {
        this.access = access;
        this.profiles = profiles;
        this.capacities = capacities;
        this.allocationCounts = allocationCounts;
        this.allocations = allocations;
        this.requests = requests;
    }

    @Transactional(readOnly = true)
    public MatchResultView match(Long userId, Long groupId, List<String> rawInterests) {
        StudentGroup group = access.requireReadAccess(userId, groupId).group();
        access.requireActive(group);
        List<String> interests = cleanInterests(rawInterests);
        String semester = group.getSemester();

        Map<Long, Integer> capacityByProfile = capacities.findBySemester(semester).stream()
                .collect(Collectors.toMap(c -> c.getProfile().getId(), SupervisorCapacity::getCapacity, (a, b) -> b));
        Map<Long, Long> pendingBySupervisor = new HashMap<>();
        for (Object[] row : requests.countPerSupervisor(SupervisionRequest.Status.PENDING)) {
            pendingBySupervisor.put((Long) row[0], (Long) row[1]);
        }

        List<Candidate> eligible = new ArrayList<>();
        List<MatchResultView.Excluded> excluded = new ArrayList<>();
        for (SupervisorProfile p : profiles.findAll()) {
            Long supervisorId = p.getUser().getId();
            String name = p.getUser().getFullName();
            int capacity = capacityByProfile.getOrDefault(p.getId(), 0);
            long used = allocationCounts.countActiveAllocations(supervisorId, semester);
            long remaining = Math.max(0, capacity - used);

            // age eligibility filter, tarpor score
            if (!p.getTracks().contains(group.getTrack())) {
                excluded.add(new MatchResultView.Excluded(supervisorId, name,
                        "Does not supervise the " + group.getTrack() + " track"));
            } else if (allocations.existsByGroupIdAndSupervisorIdAndStatus(groupId, supervisorId, Allocation.Status.ACTIVE)) {
                excluded.add(new MatchResultView.Excluded(supervisorId, name, "Already supervises your group"));
            } else if (remaining == 0) {
                excluded.add(new MatchResultView.Excluded(supervisorId, name,
                        "No free slots in " + semester + " (" + used + " of " + capacity + " used)"));
            } else {
                eligible.add(new Candidate(p, capacity, remaining,
                        pendingBySupervisor.getOrDefault(supervisorId, 0L)));
            }
        }

        List<SupervisorMatchView> scored = eligible.stream()
                .map(c -> score(c, interests))
                .sorted(Comparator.comparingInt(SupervisorMatchView::score).reversed()
                        .thenComparing(Comparator.comparingLong(SupervisorMatchView::remainingSlots).reversed())
                        .thenComparing(v -> v.fullName().toLowerCase(Locale.ROOT)))
                .toList();
        List<SupervisorMatchView> ranked = new ArrayList<>();
        for (int i = 0; i < scored.size(); i++) {
            SupervisorMatchView v = scored.get(i);
            ranked.add(new SupervisorMatchView(i + 1, v.supervisorId(), v.profileId(), v.fullName(), v.officeRoom(),
                    v.researchAreas(), v.matchedInterests(), v.capacity(), v.remainingSlots(),
                    v.pendingRequests(), v.score(), v.breakdown()));
        }
        excluded.sort(Comparator.comparing(e -> e.fullName().toLowerCase(Locale.ROOT)));
        return new MatchResultView(groupId, group.getTrack(), semester, interests, FORMULA, ranked, excluded);
    }

    private record Candidate(SupervisorProfile profile, int capacity, long remaining, long pending) {
    }

    private SupervisorMatchView score(Candidate c, List<String> interests) {
        SupervisorProfile p = c.profile();
        List<String> areas = p.getResearchAreas().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
        List<String> matched = interests.stream()
                .filter(i -> areas.stream().anyMatch(a -> phraseMatches(i, a)))
                .toList();

        double interestValue = interests.isEmpty() ? 0 : (double) matched.size() / interests.size();
        double capacityValue = (double) c.remaining() / c.capacity();
        double workloadValue = 1.0 / (1 + c.pending());

        List<ScorePart> parts = List.of(
                part("Interest match", INTEREST_WEIGHT, interestValue, interests.isEmpty()
                        ? "No interests given, so this part is 0 for everyone"
                        : "Matches " + matched.size() + " of " + interests.size() + " interests"
                                + (matched.isEmpty() ? "" : ": " + String.join(", ", matched))),
                part("Free capacity", CAPACITY_WEIGHT, capacityValue,
                        c.remaining() + " of " + c.capacity() + " slots free"),
                part("Low workload", WORKLOAD_WEIGHT, workloadValue,
                        c.pending() + " pending request" + (c.pending() == 1 ? "" : "s") + " waiting for this supervisor"));
        int total = (int) Math.round(parts.stream().mapToDouble(ScorePart::points).sum());

        return new SupervisorMatchView(0, p.getUser().getId(), p.getId(), p.getUser().getFullName(),
                p.getOfficeRoom(), areas, matched, c.capacity(), c.remaining(), c.pending(), total, parts);
    }

    private static ScorePart part(String factor, double weight, double value, String explanation) {
        double points = Math.round(weight * value * 1000) / 10.0;
        return new ScorePart(factor, weight, Math.round(value * 100) / 100.0, points, explanation);
    }

    /**
     * Whole-word match, case-insensitive: "learning" matches "Machine Learning",
     * but "AI" does not match "Blockchain" just because the letters appear inside it.
     */
    static boolean phraseMatches(String interest, String area) {
        Set<String> i = words(interest);
        Set<String> a = words(area);
        return !i.isEmpty() && !a.isEmpty() && (a.containsAll(i) || i.containsAll(a));
    }

    private static Set<String> words(String s) {
        return Arrays.stream(s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(w -> !w.isEmpty())
                .collect(Collectors.toSet());
    }

    private static List<String> cleanInterests(List<String> raw) {
        if (raw == null) {
            return List.of();
        }
        Set<String> seen = new LinkedHashSet<>();
        Map<String, String> original = new HashMap<>();
        for (String s : raw) {
            if (s == null || s.isBlank()) {
                continue;
            }
            String t = s.trim();
            if (t.length() > MAX_INTEREST_LENGTH) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Each interest must be at most " + MAX_INTEREST_LENGTH + " characters");
            }
            String key = t.toLowerCase(Locale.ROOT);
            if (seen.add(key)) {
                original.put(key, t);
            }
        }
        if (seen.size() > MAX_INTERESTS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give at most " + MAX_INTERESTS + " interests");
        }
        return seen.stream().map(original::get).toList();
    }
}
