package com.thesismate.service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.ApprovePlacementRequest;
import com.thesismate.dto.CompanyView;
import com.thesismate.dto.NewCompanyRequest;
import com.thesismate.dto.PlacementRequest;
import com.thesismate.dto.PlacementView;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.Company;
import com.thesismate.model.GroupMember;
import com.thesismate.model.PlacementApplication;
import com.thesismate.model.PlacementDecisionLog;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.SupervisionRequest;
import com.thesismate.model.SupervisorRole;
import com.thesismate.model.Track;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.CompanyRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.PlacementApplicationRepository;
import com.thesismate.repository.PlacementDecisionLogRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.repository.SupervisionRequestRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/**
 * F21: an internship student applies for a placement at an approved company or proposes a new one.
 * The Chairperson approves (and assigns an internal supervisor, capacity checked through F1) or rejects
 * with a reason. Every step is written to the decision log.
 */
@Service
public class PlacementService {

    private static final EnumSet<PlacementApplication.Status> ACTIVE =
            EnumSet.of(PlacementApplication.Status.PENDING, PlacementApplication.Status.APPROVED);

    private final PlacementApplicationRepository applications;
    private final PlacementDecisionLogRepository logs;
    private final CompanyRepository companies;
    private final AppUserRepository users;
    private final GroupMemberRepository members;
    private final StudentGroupRepository groups;
    private final AllocationRepository allocations;
    private final SupervisionRequestRepository requests;
    private final SupervisorCapacityLookup lookup;
    private final EntityManager entityManager;

    public PlacementService(PlacementApplicationRepository applications, PlacementDecisionLogRepository logs,
                            CompanyRepository companies, AppUserRepository users, GroupMemberRepository members,
                            StudentGroupRepository groups, AllocationRepository allocations,
                            SupervisionRequestRepository requests, SupervisorCapacityLookup lookup,
                            EntityManager entityManager) {
        this.applications = applications;
        this.logs = logs;
        this.companies = companies;
        this.users = users;
        this.members = members;
        this.groups = groups;
        this.allocations = allocations;
        this.requests = requests;
        this.lookup = lookup;
        this.entityManager = entityManager;
    }

    // ---- student side ----

    @Transactional(readOnly = true)
    public List<CompanyView> approvedCompanies() {
        return companies.findByApprovedTrueOrderByNameAsc().stream().map(this::toCompanyView).toList();
    }

    @Transactional
    public PlacementView submit(Long studentId, PlacementRequest req) {
        AppUser student = requireUser(studentId);
        if (student.getRole() != Role.STUDENT) {
            throw error(HttpStatus.FORBIDDEN, "Only students can apply for an internship placement");
        }
        StudentGroup group = members.findByMemberIdAndActiveTrue(studentId).map(GroupMember::getGroup)
                .orElseThrow(() -> error(HttpStatus.CONFLICT, "Register for the Internship track first"));
        if (group.getTrack() != Track.INTERNSHIP || group.getStatus() != StudentGroup.Status.ACTIVE) {
            throw error(HttpStatus.CONFLICT, "Only students in an active Internship group can apply");
        }
        if (members.countByGroupIdAndActiveTrue(group.getId()) != 1) {
            throw error(HttpStatus.CONFLICT, "An internship group must have exactly one student");
        }
        // ekjon student er ekta active (pending/approved) application e thakbe
        if (applications.existsByStudentIdAndStatusIn(studentId, ACTIVE)) {
            throw error(HttpStatus.CONFLICT, "You already have an active placement application");
        }
        if (!req.endDate().isAfter(req.startDate())) {
            throw error(HttpStatus.BAD_REQUEST, "The end date must be after the start date");
        }
        Company company = resolveCompany(student, req);

        PlacementApplication app = applications.save(new PlacementApplication(
                student, group, company, req.jobRole(), req.startDate(), req.endDate(),
                req.industrySupervisorName(), req.industrySupervisorTitle(),
                req.industrySupervisorEmail(), req.industrySupervisorPhone()));
        log(app, PlacementDecisionLog.Action.SUBMITTED, null, student);
        return toView(app);
    }

    @Transactional
    public PlacementView withdraw(Long studentId, Long applicationId) {
        PlacementApplication app = find(applicationId);
        if (!app.getStudent().getId().equals(studentId)) {
            throw error(HttpStatus.FORBIDDEN, "This is not your application");
        }
        requirePending(app);
        app.withdraw();
        log(app, PlacementDecisionLog.Action.WITHDRAWN, null, app.getStudent());
        return toView(app);
    }

    @Transactional(readOnly = true)
    public List<PlacementView> mine(Long studentId) {
        return applications.findByStudentIdOrderByCreatedAtDesc(studentId).stream().map(this::toView).toList();
    }

    // ---- chairperson side ----

    @Transactional(readOnly = true)
    public List<PlacementView> forChairperson(PlacementApplication.Status status) {
        List<PlacementApplication> found = status == null
                ? applications.findAllByOrderByCreatedAtDesc()
                : applications.findByStatusOrderByCreatedAtAsc(status);
        return found.stream().map(this::toView).toList();
    }

    /**
     * One transaction: lock the faculty member and the group (same order as F7 accept), re-check capacity,
     * record an accepted supervision request + allocation, approve a proposed company, log the decision.
     */
    @Transactional
    public PlacementView approve(Long chairpersonId, Long applicationId, ApprovePlacementRequest req) {
        AppUser chair = requireUser(chairpersonId);
        PlacementApplication app = find(applicationId);
        requirePending(app);

        AppUser faculty = users.findById(req.supervisorId())
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Supervisor not found"));
        if (faculty.getRole() != Role.SUPERVISOR) {
            throw error(HttpStatus.BAD_REQUEST, "The internal supervisor must be a faculty supervisor");
        }
        entityManager.find(AppUser.class, faculty.getId(), LockModeType.PESSIMISTIC_WRITE);
        StudentGroup group = groups.findByIdForUpdate(app.getGroup().getId())
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Group not found"));
        entityManager.refresh(app);
        requirePending(app);

        if (!lookup.tracksFor(faculty.getId()).contains(Track.INTERNSHIP)) {
            throw error(HttpStatus.BAD_REQUEST, faculty.getFullName() + " does not supervise the Internship track");
        }
        if (allocations.existsByGroupIdAndSupervisorIdAndStatus(group.getId(), faculty.getId(), Allocation.Status.ACTIVE)) {
            throw error(HttpStatus.CONFLICT, faculty.getFullName() + " is already assigned to this intern");
        }
        if (allocations.countByGroupIdAndSupervisorRoleAndStatus(group.getId(), req.role(), Allocation.Status.ACTIVE)
                >= SupervisionRequestService.MAX_PER_ROLE) {
            throw error(HttpStatus.CONFLICT, "This intern already has the maximum number of that role");
        }
        // F1 capacity check: used slot allocation theke count hoy
        long used = allocations.countBySupervisorIdAndSemesterAndStatus(
                faculty.getId(), group.getSemester(), Allocation.Status.ACTIVE);
        if (used >= lookup.capacityFor(faculty.getId(), group.getSemester())) {
            throw error(HttpStatus.CONFLICT, faculty.getFullName() + " has no free slots in " + group.getSemester());
        }

        SupervisionRequest assignment = new SupervisionRequest(group, faculty, req.role(),
                "Internship placement #" + app.getId() + " at " + app.getCompany().getName()
                        + " approved by the Chairperson",
                chair, LocalDateTime.now().plusDays(SupervisionRequestService.REQUEST_VALIDITY_DAYS));
        assignment.accept();
        requests.save(assignment);
        allocations.save(new Allocation(group, faculty, req.role(), group.getSemester(), assignment));

        if (!app.getCompany().isApproved()) {
            app.getCompany().approve();
        }
        app.approve(chair, req.reason(), faculty, req.role());
        log(app, PlacementDecisionLog.Action.APPROVED, req.reason(), chair);
        return toView(app);
    }

    @Transactional
    public PlacementView reject(Long chairpersonId, Long applicationId, String reason) {
        AppUser chair = requireUser(chairpersonId);
        if (reason == null || reason.isBlank()) {
            throw error(HttpStatus.BAD_REQUEST, "A reason is required to reject an application");
        }
        PlacementApplication app = find(applicationId);
        requirePending(app);
        app.reject(chair, reason);
        log(app, PlacementDecisionLog.Action.REJECTED, reason, chair);
        return toView(app);
    }

    // ---- helpers ----

    private Company resolveCompany(AppUser student, PlacementRequest req) {
        boolean fromList = req.companyId() != null;
        boolean proposal = req.newCompany() != null;
        if (fromList == proposal) {
            throw error(HttpStatus.BAD_REQUEST, "Choose a company from the list or propose a new one, not both");
        }
        if (fromList) {
            Company company = companies.findById(req.companyId())
                    .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Company not found"));
            if (!company.isApproved()) {
                throw error(HttpStatus.BAD_REQUEST, "This company is not on the approved list yet");
            }
            return company;
        }
        NewCompanyRequest nc = req.newCompany();
        if (companies.existsByNameIgnoreCase(nc.name().trim())) {
            throw error(HttpStatus.CONFLICT, "A company with this name already exists. Pick it from the list");
        }
        return companies.save(new Company(nc.name(), nc.website(), nc.address(), nc.industry(),
                nc.description(), false, student));
    }

    private void log(PlacementApplication app, PlacementDecisionLog.Action action, String reason, AppUser actor) {
        logs.save(new PlacementDecisionLog(app, action, reason, actor));
    }

    private PlacementApplication find(Long id) {
        return applications.findById(id)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Application not found"));
    }

    private void requirePending(PlacementApplication app) {
        if (app.getStatus() != PlacementApplication.Status.PENDING) {
            throw error(HttpStatus.CONFLICT, "This application is already " + app.getStatus().name().toLowerCase());
        }
    }

    private AppUser requireUser(Long id) {
        return users.findById(id).orElseThrow(() -> error(HttpStatus.UNAUTHORIZED, "Not logged in"));
    }

    private CompanyView toCompanyView(Company c) {
        return new CompanyView(c.getId(), c.getName(), c.getWebsite(), c.getAddress(), c.getIndustry(),
                c.getDescription(), c.isApproved());
    }

    private PlacementView toView(PlacementApplication a) {
        List<PlacementView.LogEntry> log = a.getId() == null ? List.of()
                : logs.findByApplicationIdOrderByCreatedAtAsc(a.getId()).stream()
                        .map(l -> new PlacementView.LogEntry(l.getAction().name(), l.getReason(),
                                l.getActor().getFullName(), l.getCreatedAt()))
                        .toList();
        AppUser sup = a.getInternalSupervisor();
        return new PlacementView(
                a.getId(), a.getStudent().getId(), a.getStudent().getFullName(), a.getStudent().getStudentId(),
                a.getGroup().getId(), a.getGroup().getSemester(), toCompanyView(a.getCompany()),
                a.getJobRole(), a.getStartDate(), a.getEndDate(),
                a.getIndustrySupervisorName(), a.getIndustrySupervisorTitle(),
                a.getIndustrySupervisorEmail(), a.getIndustrySupervisorPhone(),
                a.getStatus().name(), a.getDecisionReason(),
                a.getDecidedBy() == null ? null : a.getDecidedBy().getFullName(), a.getDecidedAt(),
                sup == null ? null : sup.getId(), sup == null ? null : sup.getFullName(), a.getInternalRole(),
                a.getCreatedAt(), log);
    }

    private ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }
}
