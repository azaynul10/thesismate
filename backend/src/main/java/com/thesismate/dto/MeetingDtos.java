package com.thesismate.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.thesismate.model.MeetingStatus;
import com.thesismate.model.Track;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** F18: request and response shapes of meeting slots, bookings and minutes. */
public final class MeetingDtos {

    private MeetingDtos() {
    }

    // ---- requests ----

    public record SlotRequest(
            @NotNull(message = "Choose a start time") LocalDateTime startsAt,
            @NotNull(message = "Choose a length") @Min(value = 15, message = "A slot is at least 15 minutes")
            @Max(value = 180, message = "A slot is at most 180 minutes") Integer durationMinutes,
            @NotBlank(message = "Give a room or a meeting link")
            @Size(max = 300, message = "At most 300 characters") String location) {
    }

    public record BookRequest(
            @NotNull(message = "Choose a slot") Long slotId,
            @NotBlank(message = "Write what you want to discuss")
            @Size(max = 2000, message = "At most 2000 characters") String agenda) {
    }

    public record RescheduleRequest(@NotNull(message = "Choose a new slot") Long slotId) {
    }

    public record CancelRequest(
            @NotBlank(message = "A reason is required") @Size(max = 500, message = "At most 500 characters") String reason) {
    }

    public record ActionInput(
            @NotBlank(message = "Describe the follow-up action")
            @Size(max = 200, message = "At most 200 characters") String description,
            Long assigneeId, LocalDate dueDate) {
    }

    public record MinutesRequest(
            @NotBlank(message = "Write the minutes") @Size(max = 10000, message = "At most 10000 characters") String minutes,
            @Size(max = 20, message = "At most 20 follow-up actions") List<@Valid @NotNull ActionInput> actions) {
    }

    // ---- responses ----

    public record MemberView(Long id, String fullName) {
    }

    public record ActionView(Long id, String description, String assigneeName, LocalDate dueDate) {
    }

    /** canChange: the notice period has not started, so the meeting can still be moved or cancelled. */
    public record MeetingView(
            Long id, Long groupId, Track track, String semester, List<MemberView> members,
            Long slotId, Long supervisorId, String supervisorName, LocalDateTime startsAt, LocalDateTime endsAt,
            String location, String agenda, MeetingStatus status, String bookedByName, LocalDateTime bookedAt,
            String cancelledByName, LocalDateTime cancelledAt, String cancelReason,
            String minutes, String minutesByName, LocalDateTime minutesAt, List<ActionView> actions,
            boolean canChange, boolean minutesDue) {
    }

    /** meeting is null while the slot is free. */
    public record SlotView(
            Long id, Long supervisorId, String supervisorName, LocalDateTime startsAt, LocalDateTime endsAt,
            String location, MeetingView meeting) {
    }

    /** The meetings page of a group. notice explains why booking is not possible, otherwise null. */
    public record GroupMeetingsView(
            Long groupId, boolean canBook, String notice, int noticeHours,
            List<SlotView> openSlots, List<MeetingView> meetings) {
    }

    public record SupervisorMeetingsView(int noticeHours, List<SlotView> slots) {
    }
}
