import { api } from './client';
import { SupervisorRole } from './supervision';

export type PlacementStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN';

export const PLACEMENT_STATUS_CLASS: Record<PlacementStatus, string> = {
  PENDING: 'text-bg-warning',
  APPROVED: 'text-bg-success',
  REJECTED: 'text-bg-danger',
  WITHDRAWN: 'text-bg-secondary',
};

export interface Company {
  id: number;
  name: string;
  website: string | null;
  address: string | null;
  industry: string | null;
  description: string | null;
  approved: boolean;
}

export interface NewCompany {
  name: string;
  website: string;
  address: string;
  industry: string;
  description: string;
}

export interface PlacementInput {
  companyId: number | null;
  newCompany: NewCompany | null;
  jobRole: string;
  startDate: string;
  endDate: string;
  industrySupervisorName: string;
  industrySupervisorTitle: string;
  industrySupervisorEmail: string;
  industrySupervisorPhone: string;
}

export interface PlacementLogEntry {
  action: string;
  reason: string | null;
  actorName: string;
  at: string;
}

export interface Placement {
  id: number;
  studentId: number;
  studentName: string;
  studentNumber: string | null;
  groupId: number;
  semester: string;
  company: Company;
  jobRole: string;
  startDate: string;
  endDate: string;
  industrySupervisorName: string;
  industrySupervisorTitle: string | null;
  industrySupervisorEmail: string;
  industrySupervisorPhone: string | null;
  status: PlacementStatus;
  decisionReason: string | null;
  decidedByName: string | null;
  decidedAt: string | null;
  internalSupervisorId: number | null;
  internalSupervisorName: string | null;
  internalRole: SupervisorRole | null;
  createdAt: string;
  log: PlacementLogEntry[];
}

export const placementsApi = {
  companies: () => api<Company[]>('/companies'),
  mine: () => api<Placement[]>('/placements/me'),
  submit: (input: PlacementInput) =>
    api<Placement>('/placements', { method: 'POST', body: JSON.stringify(input) }),
  withdraw: (id: number) => api<Placement>(`/placements/${id}/withdraw`, { method: 'POST' }),
  forChairperson: (status: PlacementStatus | '') =>
    api<Placement[]>(`/chairperson/placements${status ? `?status=${status}` : ''}`),
  approve: (id: number, supervisorId: number, role: SupervisorRole, reason: string) =>
    api<Placement>(`/chairperson/placements/${id}/approve`, {
      method: 'POST',
      body: JSON.stringify({ supervisorId, role, reason }),
    }),
  reject: (id: number, reason: string) =>
    api<Placement>(`/chairperson/placements/${id}/reject`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    }),
};
