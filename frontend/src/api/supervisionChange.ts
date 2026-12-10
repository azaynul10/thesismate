import { api } from './client';

export type ChangeStatus =
  | 'PENDING_SUPERVISOR'
  | 'PENDING_COORDINATOR'
  | 'APPROVED'
  | 'REJECTED_BY_SUPERVISOR'
  | 'REJECTED_BY_COORDINATOR'
  | 'WITHDRAWN';

export interface SupervisionChange {
  id: number;
  groupId: number;
  track: string;
  semester: string;
  allocationId: number;
  currentSupervisorId: number;
  currentSupervisorName: string;
  newSupervisorId: number;
  newSupervisorName: string;
  role: string;
  reason: string;
  status: ChangeStatus;
  supervisorResponseReason: string | null;
  coordinatorDecisionReason: string | null;
  groupMembers: string[];
  createdAt: string;
  supervisorRespondedAt: string | null;
  closedAt: string | null;
}

const json = { 'Content-Type': 'application/json' };

export const supervisionChangeApi = {
  forGroup: (groupId: number) =>
    api<SupervisionChange[]>(`/groups/${groupId}/change-requests`),

  create: (groupId: number, allocationId: number, newSupervisorId: number, reason: string) =>
    api<SupervisionChange>(`/groups/${groupId}/change-requests`, {
      method: 'POST',
      headers: json,
      body: JSON.stringify({ allocationId, newSupervisorId, reason }),
    }),

  withdraw: (changeId: number) =>
    api<SupervisionChange>(`/change-requests/${changeId}/withdraw`, { method: 'POST' }),

  pendingForSupervisor: () => api<SupervisionChange[]>('/supervisor/change-requests'),

  supervisorAccept: (changeId: number) =>
    api<SupervisionChange>(`/supervisor/change-requests/${changeId}/accept`, { method: 'POST' }),

  supervisorReject: (changeId: number, reason: string) =>
    api<SupervisionChange>(`/supervisor/change-requests/${changeId}/reject`, {
      method: 'POST',
      headers: json,
      body: JSON.stringify({ reason }),
    }),

  pendingForCoordinator: () => api<SupervisionChange[]>('/coordinator/change-requests'),

  approve: (changeId: number) =>
    api<SupervisionChange>(`/coordinator/change-requests/${changeId}/approve`, { method: 'POST' }),

  coordinatorReject: (changeId: number, reason: string) =>
    api<SupervisionChange>(`/coordinator/change-requests/${changeId}/reject`, {
      method: 'POST',
      headers: json,
      body: JSON.stringify({ reason }),
    }),
};