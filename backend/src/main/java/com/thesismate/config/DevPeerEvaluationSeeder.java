package com.thesismate.config;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Milestone;
import com.thesismate.model.MilestoneTask;
import com.thesismate.model.PeerRating;
import com.thesismate.model.Phase;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.TaskSource;
import com.thesismate.model.TaskStatus;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.MilestoneRepository;
import com.thesismate.repository.MilestoneTaskRepository;
import com.thesismate.repository.PeerRatingRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.repository.SupervisionRequestRepository;

/**
 * Dev-only story for F9. student5, student6 and student7 form a thesis group supervised by supervisor1 with
 * three milestones: "Proposal draft" (complete, already rated by everyone, student7 comes out as a low
 * contributor), "Literature review" (due yesterday, open for ratings, nobody has rated yet) and "Prototype"
 * (due in two weeks, not open). Dates are relative to the day the app starts. Skipped when one of the three
 * students already belongs to a group. Safe to run repeatedly. Not created in tests or production.
 */
@Component
@Profile("dev")
@ConditionalOnProperty(name = "thesismate.seed", havingValue = "true")
public class DevPeerEvaluationSeeder {

    static final String SEMESTER = "Fall 2026";

    private final AppUserRepository users;
    private final StudentGroupRepository groups;
    private final GroupMemberRepository members;
    private final SupervisionRequestRepository requests;
    private final AllocationRepository allocations;
    private final MilestoneRepository milestones;
    private final MilestoneTaskRepository tasks;
    private final PeerRatingRepository ratings;

    public DevPeerEvaluationSeeder(AppUserRepository users, StudentGroupRepository groups,
                                   GroupMemberRepository members, SupervisionRequestRepository requests,
                                   AllocationRepository allocations, MilestoneRepository milestones,
                                   MilestoneTaskRepository tasks, PeerRatingRepository ratings) {
        this.users = users;
        this.groups = groups;
        this.members = members;
        this.requests = requests;
        this.allocations = allocations;
        this.milestones = milestones;
        this.tasks = tasks;
        this.ratings = ratings;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seed() {
        AppUser s5 = users.findByEmail("student5@thesismate.test").orElse(null);
        AppUser s6 = users.findByEmail("student6@thesismate.test").orElse(null);
        AppUser s7 = users.findByEmail("student7@thesismate.test").orElse(null);
        AppUser supervisor = users.findByEmail("supervisor1@thesismate.test").orElse(null);
        if (s5 == null || s6 == null || s7 == null || supervisor == null
                || members.existsByMemberIdAndActiveTrue(s5.getId())
                || members.existsByMemberIdAndActiveTrue(s6.getId())
                || members.existsByMemberIdAndActiveTrue(s7.getId())) {
            return;
        }
        LocalDate today = LocalDate.now();
        LocalDateTime now = LocalDateTime.now();

        StudentGroup group = groups.save(new StudentGroup(Track.THESIS, SEMESTER, s5));
        members.save(new GroupMember(group, s5));
        members.save(new GroupMember(group, s6));
        members.save(new GroupMember(group, s7));

        SupervisionRequest request = new SupervisionRequest(group, supervisor, SupervisorRole.SUPERVISOR,
                "Dev seed: peer evaluation demo group", s5, now.plusDays(7));
        request.accept();
        requests.save(request);
        allocations.save(new Allocation(group, supervisor, SupervisorRole.SUPERVISOR, SEMESTER, request));

        Milestone proposal = milestones.save(new Milestone(group, "Proposal draft", null, Phase.PRE_THESIS_1,
                today.minusDays(21), 1, false, null, s5));
        Milestone review = milestones.save(new Milestone(group, "Literature review", null, Phase.PRE_THESIS_1,
                today.minusDays(1), 2, false, null, s5));
        milestones.save(new Milestone(group, "Prototype", null, Phase.PRE_THESIS_1, today.plusDays(14), 3, false,
                null, s5));

        MilestoneTask done = new MilestoneTask(proposal, "Write the proposal", null, s5, today.minusDays(22),
                TaskSource.MANUAL, null, s5);
        done.changeStatus(TaskStatus.DONE, now.minusDays(22));
        tasks.save(done);
        tasks.save(new MilestoneTask(review, "Collect twenty papers", null, s6, today.plusDays(2),
                TaskSource.MANUAL, null, s5));

        // "Proposal draft": everyone rated everyone. student7 received low scores from both teammates.
        rate(proposal, s5, s6, 4, now.minusDays(20));
        rate(proposal, s5, s7, 2, now.minusDays(20));
        rate(proposal, s6, s5, 5, now.minusDays(19));
        rate(proposal, s6, s7, 2, now.minusDays(19));
        rate(proposal, s7, s5, 4, now.minusDays(18));
        rate(proposal, s7, s6, 4, now.minusDays(18));
    }

    private void rate(Milestone milestone, AppUser rater, AppUser ratee, int score, LocalDateTime at) {
        ratings.save(new PeerRating(milestone, rater, ratee, score, score, score, score, at));
    }
}
