import { api } from './client';
import type { Phase } from './submissions';
import type { ReportStatus } from './reports';

// F13: approval queue, decisions with their log, and the final defense list.

export type Track = 'THESIS' | 'PROJECT' | 'INTERNSHIP';

export interface ApprovalItem {
  reportId: number;
  groupId: number;
  track: Track;
  semester: string;
  phase: Phase;
  status: ReportStatus;
  latestVersionId: number | null;
  latestVersionNo: number | null;
}

export interface Decision {
  id: number;
  versionId: number | null;
  fromStatus: ReportStatus;
  toStatus: ReportStatus;
  decidedByName: string;
  reason: string;
  decidedAt: string;
}

export interface DefenseApproval {
  id: number;
  groupId: number;
  track: Track;
  semester: string;
  supervisorName: string;
  submittedAt: string;
}

export const approvalsApi = {
  queue: () => api<ApprovalItem[]>('/approvals/queue'),
  decide: (reportId: number, decision: ReportStatus, reason: string, versionId: number | null) =>
    api<Decision>(`/reports/${reportId}/decisions`, {
      method: 'POST',
      body: JSON.stringify({ decision, reason, versionId }),
    }),
  log: (reportId: number) => api<Decision[]>(`/reports/${reportId}/decisions`),
  defenseList: () => api<DefenseApproval[]>('/defense-list'),
  submitDefenseList: (groupIds: number[]) =>
    api<DefenseApproval[]>('/defense-list', { method: 'POST', body: JSON.stringify({ groupIds }) }),
};
