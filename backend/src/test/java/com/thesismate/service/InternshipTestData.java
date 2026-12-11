package com.thesismate.service;

import java.time.LocalDate;

import org.springframework.test.util.ReflectionTestUtils;

import com.thesismate.model.AppUser;
import com.thesismate.model.Company;
import com.thesismate.model.PlacementApplication;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.Track;

/**
 * F22 test data: an internship from Mon 2 Nov 2026 to Sun 6 Dec 2026, which is exactly 5 weeks,
 * approved with one internal supervisor.
 */
final class InternshipTestData {

    static final LocalDate START = LocalDate.of(2026, 11, 2);
    static final LocalDate END = LocalDate.of(2026, 12, 6);

    final AppUser student = person(1L, "20000004", Role.STUDENT);
    final AppUser supervisor = person(20L, null, Role.SUPERVISOR);
    final AppUser otherSupervisor = person(21L, null, Role.SUPERVISOR);
    final AppUser coordinator = person(40L, null, Role.COORDINATOR);
    final AppUser chairperson = person(30L, null, Role.CHAIRPERSON);
    final StudentGroup group;
    final PlacementApplication placement;

    InternshipTestData() {
        group = new StudentGroup(Track.INTERNSHIP, "Fall 2026", student);
        ReflectionTestUtils.setField(group, "id", 10L);
        placement = newPlacement(100L, START, END);
        placement.approve(chairperson, "Approved", supervisor, SupervisorRole.SUPERVISOR);
    }

    PlacementApplication newPlacement(long id, LocalDate start, LocalDate end) {
        Company company = new Company("Padma Soft Ltd", null, "Dhaka", "Software", "Apps", true, null);
        PlacementApplication p = new PlacementApplication(student, group, company, "Backend intern", start, end,
                "Karim Rahman", "CTO", "karim@padmasoft.test", null);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }

    static AppUser person(long id, String studentId, Role role) {
        AppUser u = new AppUser("u" + id + "@thesismate.test", "User " + id, role, "pw", studentId);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }
}
