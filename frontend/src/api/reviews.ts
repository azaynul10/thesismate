import { api } from './client';

// F12: supervisor review threads on a report version.

export type ThreadStatus = 'OPEN' | 'RESOLVED' | 'REVISION_REQUESTED';

export interface ReviewMessage {
  id: number;
  authorName: string;
  authorRole: string;
  body: string;
  createdAt: string;
}

export interface ReviewThread {
  id: number;
  reportVersionId: number;
  sectionLabel: string;
  pageNumber: number | null;
  status: ThreadStatus;
  createdByName: string;
  createdAt: string;
  closedByName: string | null;
  closedAt: string | null;
  messages: ReviewMessage[];
}

const json = (body: unknown) => ({
  method: 'POST',
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify(body),
});

export const reviewsApi = {
  list: (versionId: number) => api<ReviewThread[]>(`/report-versions/${versionId}/review-threads`),
  open: (versionId: number, data: { sectionLabel: string; pageNumber: number | null; body: string }) =>
    api<ReviewThread>(`/report-versions/${versionId}/review-threads`, json(data)),
  reply: (threadId: number, body: string) =>
    api<ReviewThread>(`/review-threads/${threadId}/messages`, json({ body })),
  resolve: (threadId: number) => api<ReviewThread>(`/review-threads/${threadId}/resolve`, { method: 'POST' }),
  requestRevision: (threadId: number) =>
    api<ReviewThread>(`/review-threads/${threadId}/request-revision`, { method: 'POST' }),
};
