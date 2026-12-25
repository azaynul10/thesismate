package com.thesismate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.MeetingDtos.ActionInput;
import com.thesismate.dto.MeetingDtos.ActionView;
import com.thesismate.dto.MeetingDtos.BookRequest;
import com.thesismate.dto.MeetingDtos.GroupMeetingsView;
import com.thesismate.dto.MeetingDtos.MeetingView;
import com.thesismate.dto.MeetingDtos.MemberView;
import com.thesismate.dto.MeetingDtos.MinutesRequest;
import com.thesismate.dto.MeetingDtos.SlotRequest;
import com.thesismate.dto.MeetingDtos.SlotView;
import com.thesismate.dto.MeetingDtos.SupervisorMeetingsView;
import com.thesismate.event.NotificationRequestedEvent;
import com.thesismate.model.Allocation;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.Meeting;
import com.thesismate.model.MeetingAction;
import com.thesismate.model.MeetingSlot;
import com.thesismate.model.MeetingSlotStatus;
import com.thesismate.model.MeetingStatus;
import com.thesismate.model.NotificationType;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.TaskSource;
import com.thesismate.repository.AllocationRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.MeetingRepository;
import com.thesismate.repository.MeetingSlotRepository;
import com.thesismate.repository.StudentGroupRepository;
import com.thesismate.service.GroupAccessService.Access;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/**
 * F18: supervisor meeting slots, bookings and minutes.
 * <ul>
 *   <li>A supervisor publishes slots; their own slots never overlap.</li>
 *   <li>Any member of a group books a free slot of one of the group's current supervisors. One slot takes one
 *       group: the slot row is locked while booking, and a unique index backs that up.</li>
 *   <li>A group cannot have two meetings at the same time.</li>
 *   <li>Moving or cancelling needs at least {@link #NOTICE_HOURS} hours before the start, for both sides.
 *       A group moves a meeting to another free slot of the same supervisor.</li>
 *   <li>Once the meeting has started its supervisor records the minutes, one time. Every follow-up action
 *       becomes an F16 task of the group.</li>
 * </ul>
 */
@Service
public class MeetingService {

    /** Meetings cannot be moved or cancelled later than this many hours before they start. */
    static final int NOTICE_HOURS = 24;

    private static final String STUDENT_PAGE = "/meetings";
    private static final String SUPERVISOR_PAGE = "/supervisor/meetings";
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH);

    private final MeetingSlotRepository slots;
    private final MeetingRepository meetings;
    private final AllocationRepository allocations;
    private final GroupMemberRepository members;
    private final StudentGroupRepository groups;
    private final GroupAccessService access;
    private final MilestoneService milestones;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public MeetingService(MeetingSlotRepository slots, MeetingRepository meetings, AllocationRepository allocations,
                          GroupMemberRepository members, StudentGroupRepository groups, GroupAccessService access,
                          MilestoneService milestones, EntityManager entityManager,
                          ApplicationEventPublisher events, Clock clock) {
        this.slots = slots;
        this.meetings = meetings;
        this.allocations = allocations;
        this.members = members;
        this.groups = groups;
        this.access = access;
        this.milestones = milestones;
        this.entityManager = entityManager;
        this.events = events;
        this.clock = clock;
    }

    // ---------- supervisor side ----------

    @Transactional
    public SlotView publishSlot(Long supervisorId, SlotRequest req) {
        LocalDateTime start = req.startsAt().withSecond(0).withNano(0);
        LocalDateTime end = start.plusMinutes(req.durationMinutes());
        if (!start.isAfter(now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A slot must start in the future");
        }
        // Publishing is serialised per supervisor, so two overlapping slots cannot slip in at the same time.
        AppUser supervisor = entityManager.find(AppUser.class, supervisorId, LockModeType.PESSIMISTIC_WRITE);
        if (slots.overlapsForSupervisor(supervisorId, start, end)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have a slot at that time");
        }
        return slotView(slots.save(new MeetingSlot(supervisor, start, end, req.location().trim(), now())), null);
    }

    /** Takes a free slot back. A booked slot has to be cancelled instead, so the group is told. */
    @Transactional
    public void withdrawSlot(Long supervisorId, Long slotId) {
        MeetingSlot slot = lockSlot(slotId);
        requireOwnSlot(supervisorId, slot);
        if (meetings.existsBySlot_IdAndStatusNot(slotId, MeetingStatus.CANCELLED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "A group has booked this slot. Cancel the meeting instead");
        }
        slot.withdraw();
        slots.save(slot);
    }

    /** All slots the supervisor has not withdrawn, oldest first, each with its live meeting if there is one. */
    @Transactional(readOnly = true)
    public SupervisorMeetingsView supervisorOverview(Long supervisorId) {
        List<MeetingSlot> mine = slots.findBySupervisor_IdAndStatusOrderByStartsAtAsc(supervisorId, MeetingSlotStatus.OPEN);
        if (mine.isEmpty()) {
            return new SupervisorMeetingsView(NOTICE_HOURS, List.of());
        }
        Map<Long, Meeting> bySlot = meetings
                .findBySlot_IdInAndStatusNot(mine.stream().map(MeetingSlot::getId).toList(), MeetingStatus.CANCELLED)
                .stream().collect(Collectors.toMap(m -> m.getSlot().getId(), Function.identity()));
        return new SupervisorMeetingsView(NOTICE_HOURS, mine.stream().map(s -> {
            Meeting m = bySlot.get(s.getId());
            return slotView(s, m == null ? null : meetingView(m));
        }).toList());
    }

    /** Records the minutes and turns every follow-up action into a task of the group. */
    @Transactional
    public MeetingView recordMinutes(Long supervisorId, Long meetingId, MinutesRequest req) {
        Meeting meeting = findMeeting(meetingId);
        MeetingSlot slot = meeting.getSlot();
        requireOwnSlot(supervisorId, slot);
        requireBooked(meeting);
        if (now().isBefore(slot.getStartsAt())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Minutes can be recorded once the meeting has started");
        }
        Long groupId = meeting.getGroup().getId();
        LocalDate day = slot.getStartsAt().toLocalDate();
        Map<Long, AppUser> people = members.findByGroupIdAndActiveTrue(groupId).stream()
                .map(GroupMember::getMember).collect(Collectors.toMap(AppUser::getId, Function.identity()));

        List<ActionInput> inputs = req.actions() == null ? List.of() : req.actions();
        for (ActionInput input : inputs) {
            AppUser assignee = null;
            if (input.assigneeId() != null) {
                assignee = people.get(input.assigneeId());
                if (assignee == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "A follow-up action can only be given to a member of this group");
                }
            }
            if (input.dueDate() != null && input.dueDate().isBefore(day)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "A follow-up action cannot be due before the meeting");
            }
            meeting.addAction(new MeetingAction(meeting, input.description().trim(), assignee, input.dueDate()));
        }
        meeting.complete(slot.getSupervisor(), req.minutes().trim(), now());
        Meeting saved = meetings.saveAndFlush(meeting); // the actions need their ids for the task references

        for (MeetingAction action : saved.getActions()) {
            milestones.addGeneratedTask(groupId, null, action.getDescription(),
                    "Follow-up from the meeting on " + slot.getStartsAt().format(WHEN) + ".", action.getDueDate(),
                    action.getAssignee() == null ? null : action.getAssignee().getId(),
                    TaskSource.MEETING_ACTION, action.taskRef(), supervisorId);
        }
        notifyMembers(groupId, null, "Meeting minutes recorded",
                slot.getSupervisor().getFullName() + " recorded the minutes of " + slot.getStartsAt().format(WHEN)
                        + ". Follow-up actions: " + saved.getActions().size() + ".");
        return meetingView(saved);
    }

    // ---------- group side ----------

    /** The group's meetings, and for members the slots they can book now. */
    @Transactional(readOnly = true)
    public GroupMeetingsView groupOverview(Long userId, Long groupId) {
        Access a = access.requireReadAccess(userId, groupId);
        List<Long> supervisorIds = supervisorIds(groupId);
        String notice = null;
        if (a.group().getStatus() != StudentGroup.Status.ACTIVE) {
            notice = "This group is no longer active, so it cannot book meetings.";
        } else if (supervisorIds.isEmpty()) {
            notice = allocations.findByGroupIdAndStatus(groupId, Allocation.Status.COMPLETED).isEmpty()
                    ? "You can book meetings once a supervisor has accepted your group."
                    : "Your supervision is completed, so there are no more meetings to book.";
        }
        boolean canBook = a.isMember() && notice == null;
        List<SlotView> open = canBook
                ? slots.findBookable(supervisorIds, now()).stream().map(s -> slotView(s, null)).toList()
                : List.of();
        List<MeetingView> list = meetings.findByGroup_IdOrderBySlot_StartsAtDescIdDesc(groupId).stream()
                .map(this::meetingView).toList();
        return new GroupMeetingsView(groupId, canBook, notice, NOTICE_HOURS, open, list);
    }

    @Transactional
    public MeetingView book(Long userId, Long groupId, BookRequest req) {
        Access a = access.requireMember(userId, groupId);
        MeetingSlot slot = lockSlot(req.slotId());
        lockGroup(groupId);
        access.requireActive(a.group());
        requireBookable(slot, groupId, -1L);
        Meeting saved = meetings.saveAndFlush(new Meeting(slot, a.group(), req.agenda().trim(), a.user(), now()));
        notifyUser(slot.getSupervisor().getId(), "Meeting booked",
                a.user().getFullName() + "'s group booked " + slot.getStartsAt().format(WHEN) + ".", SUPERVISOR_PAGE);
        notifyMembers(groupId, userId, "Meeting booked",
                a.user().getFullName() + " booked a meeting with " + slot.getSupervisor().getFullName() + " on "
                        + slot.getStartsAt().format(WHEN) + ".");
        return meetingView(saved);
    }

    /** Moves the meeting to another free slot of the same supervisor. The old slot becomes free again. */
    @Transactional
    public MeetingView reschedule(Long userId, Long meetingId, Long newSlotId) {
        Meeting meeting = findMeeting(meetingId);
        Long groupId = meeting.getGroup().getId();
        Access a = access.requireMember(userId, groupId);
        access.requireActive(a.group());
        requireBooked(meeting);
        requireNotice(meeting);
        MeetingSlot old = meeting.getSlot();
        if (old.getId().equals(newSlotId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The meeting is already in that slot");
        }
        MeetingSlot target = lockSlot(newSlotId);
        lockGroup(groupId);
        if (!target.getSupervisor().getId().equals(old.getSupervisor().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Choose another slot of the same supervisor, or cancel and book a new meeting");
        }
        requireBookable(target, groupId, meetingId);
        String from = old.getStartsAt().format(WHEN);
        meeting.moveTo(target);
        Meeting saved = meetings.saveAndFlush(meeting);
        String text = "The meeting on " + from + " moved to " + target.getStartsAt().format(WHEN) + ".";
        notifyUser(target.getSupervisor().getId(), "Meeting rescheduled", text, SUPERVISOR_PAGE);
        notifyMembers(groupId, userId, "Meeting rescheduled", text);
        return meetingView(saved);
    }

    /**
     * Cancels a meeting, by a member of the group or by its supervisor. The slot becomes free again when the
     * group cancels; when the supervisor cancels they are not available, so the slot is withdrawn too.
     */
    @Transactional
    public MeetingView cancel(Long userId, Long meetingId, String reason) {
        Meeting meeting = findMeeting(meetingId);
        Long groupId = meeting.getGroup().getId();
        MeetingSlot slot = meeting.getSlot();
        boolean bySupervisor = slot.getSupervisor().getId().equals(userId);
        AppUser user = bySupervisor ? slot.getSupervisor() : access.requireMember(userId, groupId).user();
        requireBooked(meeting);
        requireNotice(meeting);
        meeting.cancel(user, reason.trim(), now());
        Meeting saved = meetings.save(meeting);
        String text = user.getFullName() + " cancelled the meeting on " + slot.getStartsAt().format(WHEN)
                + ". Reason: " + reason.trim();
        if (bySupervisor) {
            slot.withdraw();
            slots.save(slot);
        } else {
            notifyUser(slot.getSupervisor().getId(), "Meeting cancelled", text, SUPERVISOR_PAGE);
        }
        notifyMembers(groupId, userId, "Meeting cancelled", text);
        return meetingView(saved);
    }

    // ---------- rules ----------

    private void requireBookable(MeetingSlot slot, Long groupId, Long exceptMeetingId) {
        if (!supervisorIds(groupId).contains(slot.getSupervisor().getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only book your own supervisors");
        }
        if (slot.getStatus() != MeetingSlotStatus.OPEN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The supervisor has withdrawn this slot");
        }
        if (!slot.getStartsAt().isAfter(now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This slot has already started");
        }
        if (meetings.existsBySlot_IdAndStatusNot(slot.getId(), MeetingStatus.CANCELLED)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This slot has just been booked. Choose another one");
        }
        if (meetings.overlapsForGroup(groupId, slot.getStartsAt(), slot.getEndsAt(), exceptMeetingId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Your group already has a meeting at that time");
        }
    }

    private void requireBooked(Meeting meeting) {
        if (meeting.getStatus() != MeetingStatus.BOOKED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This meeting is already " + meeting.getStatus().name().toLowerCase(Locale.ENGLISH));
        }
    }

    private void requireNotice(Meeting meeting) {
        if (!noticeRespected(meeting)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Meetings can only be moved or cancelled at least " + NOTICE_HOURS + " hours before they start");
        }
    }

    private boolean noticeRespected(Meeting meeting) {
        return !now().isAfter(meeting.getSlot().getStartsAt().minusHours(NOTICE_HOURS));
    }

    private void requireOwnSlot(Long supervisorId, MeetingSlot slot) {
        if (!slot.getSupervisor().getId().equals(supervisorId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This is not your slot");
        }
    }

    // ---------- helpers ----------

    // Lock order is always slot first, then group.
    private MeetingSlot lockSlot(Long slotId) {
        return slots.findByIdForUpdate(slotId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Slot not found"));
    }

    private void lockGroup(Long groupId) {
        groups.findByIdForUpdate(groupId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found"));
    }

    private Meeting findMeeting(Long id) {
        return meetings.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting not found"));
    }

    private List<Long> supervisorIds(Long groupId) {
        return allocations.findByGroupIdAndStatus(groupId, Allocation.Status.ACTIVE).stream()
                .map(al -> al.getSupervisor().getId()).distinct().toList();
    }

    private void notifyUser(Long userId, String title, String message, String link) {
        events.publishEvent(new NotificationRequestedEvent(userId, NotificationType.MEETING, title, message, link));
    }

    /** Everyone in the group except the person who did it. */
    private void notifyMembers(Long groupId, Long exceptUserId, String title, String message) {
        members.findByGroupIdAndActiveTrue(groupId).stream()
                .map(m -> m.getMember().getId())
                .filter(id -> !id.equals(exceptUserId))
                .forEach(id -> notifyUser(id, title, message, STUDENT_PAGE));
    }

    private SlotView slotView(MeetingSlot s, MeetingView meeting) {
        return new SlotView(s.getId(), s.getSupervisor().getId(), s.getSupervisor().getFullName(),
                s.getStartsAt(), s.getEndsAt(), s.getLocation(), meeting);
    }

    private MeetingView meetingView(Meeting m) {
        MeetingSlot s = m.getSlot();
        StudentGroup g = m.getGroup();
        List<MemberView> people = members.findByGroupIdAndActiveTrue(g.getId()).stream()
                .map(gm -> new MemberView(gm.getMember().getId(), gm.getMember().getFullName())).toList();
        List<ActionView> actions = m.getActions().stream()
                .map(x -> new ActionView(x.getId(), x.getDescription(), nameOf(x.getAssignee()), x.getDueDate())).toList();
        boolean booked = m.getStatus() == MeetingStatus.BOOKED;
        return new MeetingView(m.getId(), g.getId(), g.getTrack(), g.getSemester(), people,
                s.getId(), s.getSupervisor().getId(), s.getSupervisor().getFullName(), s.getStartsAt(), s.getEndsAt(),
                s.getLocation(), m.getAgenda(), m.getStatus(), m.getBookedBy().getFullName(), m.getBookedAt(),
                nameOf(m.getCancelledBy()), m.getCancelledAt(), m.getCancelReason(),
                m.getMinutes(), nameOf(m.getMinutesBy()), m.getMinutesAt(), actions,
                booked && noticeRespected(m), booked && !now().isBefore(s.getStartsAt()));
    }

    private static String nameOf(AppUser user) {
        return user == null ? null : user.getFullName();
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
