package com.thesismate.config;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.repository.SupervisionRequestRepository;

/**
 * Dev-only dummy data for F4: a finished Fall 2026 thesis supervision by supervisor2 for student1 to student4.
 * The allocation is COMPLETED (the real F7 state) and the memberships are inactive, so these students
 * can still form new groups. Safe to run repeatedly. Not created in tests or production.
 */
@Component
@Profile("dev")
@ConditionalOnProperty(name = "thesismate.seed", havingValue = "true")
public class DevCompletedSupervisionSeeder {

    static final String SEMESTER = "Fall 2026";

    private final AppUserRepository users;
    private final StudentGroupRepository groups;
    private final GroupMemberRepository members;
    private final SupervisionRequestRepository requests;
    private final AllocationRepository allocations;

    public DevCompletedSupervisionSeeder(AppUserRepository users, StudentGroupRepository groups,
                                         GroupMemberRepository members, SupervisionRequestRepository requests,
                                         AllocationRepository allocations) {
        this.users = users;
        this.groups = groups;
        this.members = members;
        this.requests = requests;
        this.allocations = allocations;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seed() {
        AppUser supervisor = users.findByEmail("supervisor2@thesismate.test").orElse(null);
        if (supervisor == null
                || !allocations.findBySupervisorIdAndStatus(supervisor.getId(), Allocation.Status.COMPLETED).isEmpty()) {
            return;
        }
        List<AppUser> students = List.of("student1", "student2", "student3", "student4").stream()
                .map(s -> users.findByEmail(s + "@thesismate.test").orElse(null))
                .toList();
        if (students.contains(null)) {
            return;
        }
        StudentGroup group = groups.save(new StudentGroup(Track.THESIS, SEMESTER, students.get(0)));
        for (AppUser s : students) {
            GroupMember m = new GroupMember(group, s);
            m.deactivate();
            members.save(m);
        }
        SupervisionRequest request = new SupervisionRequest(group, supervisor, SupervisorRole.SUPERVISOR,
                "Dev seed: finished Fall 2026 thesis supervision", students.get(0), LocalDateTime.now().plusDays(7));
        request.accept();
        requests.save(request);
        Allocation allocation = new Allocation(group, supervisor, SupervisorRole.SUPERVISOR, SEMESTER, request);
        allocation.complete();
        allocations.save(allocation);
    }
}