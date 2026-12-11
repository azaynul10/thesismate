package com.thesismate.config;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.Company;
import com.thesismate.model.GroupMember;
import com.thesismate.model.LogbookEntry;
import com.thesismate.model.PlacementApplication;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.CompanyRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.InternshipPlacementRepository;
import com.thesismate.repository.LogbookEntryRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.repository.SupervisionRequestRepository;

/**
 * Dev-only story for F22. student9 is an intern at Padma Soft Ltd, approved by the chairperson, with
 * supervisor3 as the internal supervisor. The placement started on a Monday five weeks ago, so it is in its
 * sixth and final week today: weeks 1 and 2 are written but not verified (flagged), weeks 3 to 5 are
 * missing, and the industry evaluation is open. The dates are relative to the day the app starts, so the
 * story works on any day. Safe to run repeatedly. Not created in tests or production.
 */
@Component
@Profile("dev")
@ConditionalOnProperty(name = "thesismate.seed", havingValue = "true")
public class DevInternshipSeeder {

    static final String SEMESTER = "Fall 2026";

    private final AppUserRepository users;
    private final CompanyRepository companies;
    private final StudentGroupRepository groups;
    private final GroupMemberRepository members;
    private final SupervisionRequestRepository requests;
    private final AllocationRepository allocations;
    private final InternshipPlacementRepository placements;
    private final LogbookEntryRepository logbook;

    public DevInternshipSeeder(AppUserRepository users, CompanyRepository companies, StudentGroupRepository groups,
                               GroupMemberRepository members, SupervisionRequestRepository requests,
                               AllocationRepository allocations, InternshipPlacementRepository placements,
                               LogbookEntryRepository logbook) {
        this.users = users;
        this.companies = companies;
        this.groups = groups;
        this.members = members;
        this.requests = requests;
        this.allocations = allocations;
        this.placements = placements;
        this.logbook = logbook;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seed() {
        AppUser student = users.findByEmail("student9@thesismate.test").orElse(null);
        AppUser supervisor = users.findByEmail("supervisor3@thesismate.test").orElse(null);
        AppUser chairperson = users.findByEmail("chairperson@thesismate.test").orElse(null);
        if (student == null || supervisor == null || chairperson == null
                || placements.findFirstByStudentIdAndStatusOrderByIdDesc(student.getId(),
                        PlacementApplication.Status.APPROVED).isPresent()) {
            return;
        }
        Company company = companies.findAll().stream()
                .filter(c -> c.getName().equalsIgnoreCase("Padma Soft Ltd"))
                .findFirst()
                .orElseGet(() -> companies.save(new Company("Padma Soft Ltd", null, "Gulshan 1, Dhaka",
                        "Software services", "Builds web and mobile apps for local banks.", true, null)));

        LocalDate start = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(5);
        LocalDate end = start.plusWeeks(6).minusDays(1);

        StudentGroup group = groups.save(new StudentGroup(Track.INTERNSHIP, SEMESTER, student));
        members.save(new GroupMember(group, student));

        PlacementApplication placement = new PlacementApplication(student, group, company, "Backend intern",
                start, end, "Karim Rahman", "Engineering Manager", "karim.rahman@padmasoft.test", "01700000000");
        placement.approve(chairperson, "Dev seed: approved", supervisor, SupervisorRole.SUPERVISOR);
        placements.save(placement);

        SupervisionRequest assignment = new SupervisionRequest(group, supervisor, SupervisorRole.SUPERVISOR,
                "Dev seed: internship placement approved", chairperson, LocalDateTime.now().plusDays(7));
        assignment.accept();
        requests.save(assignment);
        allocations.save(new Allocation(group, supervisor, SupervisorRole.SUPERVISOR, SEMESTER, assignment));

        LocalDateTime now = LocalDateTime.now();
        logbook.save(new LogbookEntry(placement, 1, "Onboarding, set up the dev environment, read the codebase.", 38,
                "Learned the team's Git flow and code review habits.", now.minusDays(30)));
        logbook.save(new LogbookEntry(placement, 2, "Fixed three small bugs in the loan statement API.", 40,
                "Learned how to debug a Spring Boot service with logs and breakpoints.", now.minusDays(23)));
    }
}
