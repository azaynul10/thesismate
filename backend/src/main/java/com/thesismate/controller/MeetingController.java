package com.thesismate.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.MeetingDtos.BookRequest;
import com.thesismate.dto.MeetingDtos.CancelRequest;
import com.thesismate.dto.MeetingDtos.GroupMeetingsView;
import com.thesismate.dto.MeetingDtos.MeetingView;
import com.thesismate.dto.MeetingDtos.MinutesRequest;
import com.thesismate.dto.MeetingDtos.RescheduleRequest;
import com.thesismate.dto.MeetingDtos.SlotRequest;
import com.thesismate.dto.MeetingDtos.SlotView;
import com.thesismate.dto.MeetingDtos.SupervisorMeetingsView;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.MeetingService;

import jakarta.validation.Valid;

/** F18: meeting slots, bookings and minutes. SecurityConfig limits /api/supervisor/** to supervisors. */
@RestController
@RequestMapping("/api")
public class MeetingController {

    private final MeetingService service;
    private final AppUserRepository users;

    public MeetingController(MeetingService service, AppUserRepository users) {
        this.service = service;
        this.users = users;
    }

    // ---- supervisor side ----

    @GetMapping("/supervisor/meeting-slots")
    public SupervisorMeetingsView mySlots(Authentication auth) {
        return service.supervisorOverview(currentUserId(auth));
    }

    @PostMapping("/supervisor/meeting-slots")
    @ResponseStatus(HttpStatus.CREATED)
    public SlotView publish(@Valid @RequestBody SlotRequest request, Authentication auth) {
        return service.publishSlot(currentUserId(auth), request);
    }

    @DeleteMapping("/supervisor/meeting-slots/{slotId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(@PathVariable Long slotId, Authentication auth) {
        service.withdrawSlot(currentUserId(auth), slotId);
    }

    @PostMapping("/supervisor/meetings/{meetingId}/minutes")
    public MeetingView minutes(@PathVariable Long meetingId, @Valid @RequestBody MinutesRequest request,
                               Authentication auth) {
        return service.recordMinutes(currentUserId(auth), meetingId, request);
    }

    // ---- group side ----

    @GetMapping("/groups/{groupId}/meetings")
    public GroupMeetingsView overview(@PathVariable Long groupId, Authentication auth) {
        return service.groupOverview(currentUserId(auth), groupId);
    }

    @PostMapping("/groups/{groupId}/meetings")
    @ResponseStatus(HttpStatus.CREATED)
    public MeetingView book(@PathVariable Long groupId, @Valid @RequestBody BookRequest request, Authentication auth) {
        return service.book(currentUserId(auth), groupId, request);
    }

    @PostMapping("/meetings/{meetingId}/reschedule")
    public MeetingView reschedule(@PathVariable Long meetingId, @Valid @RequestBody RescheduleRequest request,
                                  Authentication auth) {
        return service.reschedule(currentUserId(auth), meetingId, request.slotId());
    }

    /** By a member of the group or by the supervisor of the meeting. */
    @PostMapping("/meetings/{meetingId}/cancel")
    public MeetingView cancel(@PathVariable Long meetingId, @Valid @RequestBody CancelRequest request,
                              Authentication auth) {
        return service.cancel(currentUserId(auth), meetingId, request.reason());
    }

    private Long currentUserId(Authentication auth) {
        return users.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"))
                .getId();
    }
}
