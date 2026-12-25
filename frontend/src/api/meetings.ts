import { api } from './client';
import { Track } from './groups';

export type MeetingStatus = 'BOOKED' | 'CANCELLED' | 'COMPLETED';

export interface MeetingAction {
  id: number;
  description: string;
  assigneeName: string | null;
  dueDate: string | null;
}

export interface Meeting {
  id: number;
  groupId: number;
  track: Track;
  semester: string;
  members: { id: number; fullName: string }[];
  slotId: number;
  supervisorId: number;
  supervisorName: string;
  startsAt: string;
  endsAt: string;
  location: string;
  agenda: string;
  status: MeetingStatus;
  bookedByName: string;
  bookedAt: string;
  cancelledByName: string | null;
  cancelledAt: string | null;
  cancelReason: string | null;
  minutes: string | null;
  minutesByName: string | null;
  minutesAt: string | null;
  actions: MeetingAction[];
  canChange: boolean;
  minutesDue: boolean;
}

export interface MeetingSlot {
  id: number;
  supervisorId: number;
  supervisorName: string;
  startsAt: string;
  endsAt: string;
  location: string;
  meeting: Meeting | null;
}

export interface GroupMeetings {
  groupId: number;
  canBook: boolean;
  notice: string | null;
  noticeHours: number;
  openSlots: MeetingSlot[];
  meetings: Meeting[];
}

export interface SupervisorMeetings {
  noticeHours: number;
  slots: MeetingSlot[];
}

export interface ActionInput {
  description: string;
  assigneeId: number | null;
  dueDate: string | null;
}

const post = (body: unknown) => ({ method: 'POST', body: JSON.stringify(body) });

export const meetingsApi = {
  ofGroup: (groupId: number) => api<GroupMeetings>(`/groups/${groupId}/meetings`),
  book: (groupId: number, slotId: number, agenda: string) =>
    api<Meeting>(`/groups/${groupId}/meetings`, post({ slotId, agenda })),
  reschedule: (meetingId: number, slotId: number) =>
    api<Meeting>(`/meetings/${meetingId}/reschedule`, post({ slotId })),
  cancel: (meetingId: number, reason: string) => api<Meeting>(`/meetings/${meetingId}/cancel`, post({ reason })),
  mySlots: () => api<SupervisorMeetings>('/supervisor/meeting-slots'),
  publish: (startsAt: string, durationMinutes: number, location: string) =>
    api<MeetingSlot>('/supervisor/meeting-slots', post({ startsAt, durationMinutes, location })),
  withdraw: (slotId: number) => api<void>(`/supervisor/meeting-slots/${slotId}`, { method: 'DELETE' }),
  recordMinutes: (meetingId: number, minutes: string, actions: ActionInput[]) =>
    api<Meeting>(`/supervisor/meetings/${meetingId}/minutes`, post({ minutes, actions })),
};
