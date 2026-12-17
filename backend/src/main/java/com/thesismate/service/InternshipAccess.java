package com.thesismate.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.model.AppUser;
import com.thesismate.model.PlacementApplication;
import com.thesismate.model.Role;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.InternshipPlacementRepository;

/** F22: finds an approved F21 placement and decides who may see or change it. */
@Component
public class InternshipAccess {

    private final InternshipPlacementRepository placements;
    private final AppUserRepository users;

    public InternshipAccess(InternshipPlacementRepository placements, AppUserRepository users) {
        this.placements = placements;
        this.users = users;
    }

    public AppUser requireUser(Long id) {
        return users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"));
    }

    /** An approved placement by id. Logbook, links and marks exist only for approved placements. */
    public PlacementApplication approved(Long placementId) {
        PlacementApplication placement = placements.findWithPeopleById(placementId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Placement not found"));
        if (placement.getStatus() != PlacementApplication.Status.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This placement is not approved");
        }
        return placement;
    }

    /** The approved placement of an intern. */
    public PlacementApplication internsPlacement(Long studentId) {
        return placements.findFirstByStudentIdAndStatusOrderByIdDesc(studentId, PlacementApplication.Status.APPROVED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "You have no approved internship placement yet"));
    }

    public boolean isIntern(AppUser user, PlacementApplication placement) {
        return placement.getStudent().getId().equals(user.getId());
    }

    public boolean isInternalSupervisor(AppUser user, PlacementApplication placement) {
        return placement.getInternalSupervisor() != null
                && placement.getInternalSupervisor().getId().equals(user.getId());
    }

    /** The people who may read a placement's logbook and marks: its internal supervisor and the committee. */
    public void requireStaff(AppUser user, PlacementApplication placement) {
        boolean committee = user.getRole() == Role.COORDINATOR || user.getRole() == Role.CHAIRPERSON;
        if (!committee && !isInternalSupervisor(user, placement)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You cannot see this placement");
        }
    }

    /** a***@company.com, so the intern sees where a link went without learning the whole address. */
    public static String maskEmail(String email) {
        int at = email == null ? -1 : email.indexOf('@');
        if (at < 1) {
            return "the industry supervisor";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
