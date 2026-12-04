import { api } from './client';
import { Track } from './groups';
import { SupervisionRequest } from './supervision';

export type TopicStatus = 'OPEN' | 'FILLED' | 'CLOSED' | 'EXPIRED';

export const TOPIC_STATUS_CLASS: Record<TopicStatus, string> = {
  OPEN: 'text-bg-success',
  FILLED: 'text-bg-warning',
  CLOSED: 'text-bg-secondary',
  EXPIRED: 'text-bg-secondary',
};

export const TOPIC_STATUS_LABEL: Record<TopicStatus, string> = {
  OPEN: 'Open',
  FILLED: 'Filled',
  CLOSED: 'Closed',
  EXPIRED: 'Deadline passed',
};

export interface TopicPost {
  id: number;
  supervisorId: number;
  supervisorName: string;
  track: Track;
  semester: string;
  title: string;
  problemStatement: string;
  prerequisites: string | null;
  positions: number;
  acceptedGroups: number;
  remainingPositions: number;
  pendingApplications: number;
  deadline: string;
  status: TopicStatus;
  applyBlockers: string[] | null;
}

export interface TopicPostInput {
  track: Track;
  semester: string;
  title: string;
  problemStatement: string;
  prerequisites: string;
  positions: number;
  deadline: string;
}

export const topicsApi = {
  board: (semester: string, track: Track | '', openOnly: boolean) => {
    const params = new URLSearchParams({ semester, openOnly: String(openOnly) });
    if (track) params.set('track', track);
    return api<TopicPost[]>(`/topic-posts?${params.toString()}`);
  },
  apply: (postId: number, pitch: string) =>
    api<SupervisionRequest>(`/topic-posts/${postId}/apply`, {
      method: 'POST',
      body: JSON.stringify({ pitch }),
    }),
  mine: () => api<TopicPost[]>('/supervisor/topic-posts'),
  create: (input: TopicPostInput) =>
    api<TopicPost>('/supervisor/topic-posts', { method: 'POST', body: JSON.stringify(input) }),
  update: (postId: number, input: TopicPostInput) =>
    api<TopicPost>(`/supervisor/topic-posts/${postId}`, { method: 'PUT', body: JSON.stringify(input) }),
  close: (postId: number) =>
    api<TopicPost>(`/supervisor/topic-posts/${postId}/close`, { method: 'POST' }),
};
