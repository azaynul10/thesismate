import { api } from './client';

export type WeekState = 'UPCOMING' | 'MISSING' | 'SUBMITTED' | 'VERIFIED';

export const WEEK_STATE_LABEL: Record<WeekState, string> = {
  UPCOMING: 'Not started',
  MISSING: 'No entry yet',
  SUBMITTED: 'Waiting for verification',
  VERIFIED: 'Verified',
};

export const WEEK_STATE_CLASS: Record<WeekState, string> = {
  UPCOMING: 'text-bg-light border text-dark',
  MISSING: 'text-bg-warning',
  SUBMITTED: 'text-bg-info',
  VERIFIED: 'text-bg-success',
};

export interface LogbookWeek {
  weekNumber: number;
  startDate: string;
  endDate: string;
  state: WeekState;
  entryId: number | null;
  tasks: string | null;
  hours: number | null;
  learning: string | null;
  submittedAt: string | null;
  verifiedAt: string | null;
  flagged: boolean;
  editable: boolean;
}

export interface DefenseGate {
  open: boolean;
  message: string;
}

export interface Logbook {
  placementId: number;
  studentName: string;
  studentNumber: string | null;
  companyName: string;
  jobRole: string;
  startDate: string;
  endDate: string;
  industrySupervisorName: string;
  industrySupervisorEmailMasked: string;
  totalWeeks: number;
  weeks: LogbookWeek[];
  evaluationReceived: boolean;
  defenseGate: DefenseGate;
}

export interface LogbookInput {
  tasks: string;
  hours: number;
  learning: string;
}

export interface LinkIssued {
  sentTo: string;
  expiresAt: string;
  /** Only staff get the link back; it is null for the intern. */
  link: string | null;
}

export interface PortalWeek {
  weekNumber: number;
  startDate: string;
  endDate: string;
  state: WeekState;
  entryId: number | null;
  tasks: string | null;
  hours: number | null;
  learning: string | null;
  submittedAt: string | null;
  verifiedAt: string | null;
  canVerify: boolean;
}

export interface Portal {
  studentName: string;
  companyName: string;
  jobRole: string;
  startDate: string;
  endDate: string;
  industrySupervisorName: string;
  linkExpiresAt: string;
  weeks: PortalWeek[];
  evaluationReceived: boolean;
  evaluationSubmittedAt: string | null;
  canEvaluate: boolean;
  evaluationNote: string;
}

export interface EvaluationInput {
  technical: number;
  communication: number;
  professionalism: number;
  initiative: number;
  comment: string;
}

export interface InternshipSummary {
  placementId: number;
  groupId: number;
  studentName: string;
  studentNumber: string | null;
  companyName: string;
  jobRole: string;
  startDate: string;
  endDate: string;
  totalWeeks: number;
  submittedWeeks: number;
  verifiedWeeks: number;
  flaggedWeeks: number[];
  evaluationReceived: boolean;
  internalMark: number | null;
  internalComment: string | null;
  industryMark: number | null;
  combinedMark: number | null;
  internalWeight: number;
  industryWeight: number;
  markNote: string;
}

export interface Weights {
  internalWeight: number;
  industryWeight: number;
  updatedByName: string | null;
  updatedAt: string;
}

export function formatDate(iso: string): string {
  return new Date(`${iso}T00:00:00`).toLocaleDateString(undefined, {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  });
}

export function formatMark(value: number | null): string {
  return value === null ? 'Not available yet' : value.toFixed(2);
}

const json = (body: unknown): RequestInit => ({ body: JSON.stringify(body) });

export const internshipApi = {
  // intern
  myLogbook: () => api<Logbook>('/internship/logbook'),
  saveWeek: (week: number, input: LogbookInput) =>
    api<LogbookWeek>(`/internship/logbook/weeks/${week}`, { method: 'PUT', ...json(input) }),
  sendMyLink: () => api<LinkIssued>('/internship/industry-link', { method: 'POST' }),

  // internal supervisor, coordinator and chairperson
  staffLogbook: (placementId: number) => api<Logbook>(`/internships/${placementId}/logbook`),
  mine: () => api<InternshipSummary[]>('/supervisor/internships'),
  sendLinkAsSupervisor: (placementId: number) =>
    api<LinkIssued>(`/supervisor/internships/${placementId}/industry-link`, { method: 'POST' }),
  saveMark: (placementId: number, mark: number, comment: string) =>
    api<InternshipSummary>(`/supervisor/internships/${placementId}/mark`, {
      method: 'PUT',
      ...json({ mark, comment }),
    }),
  coordinatorList: () => api<InternshipSummary[]>('/coordinator/internships'),
  chairpersonList: () => api<InternshipSummary[]>('/chairperson/internships'),
  sendLinkAsCoordinator: (placementId: number) =>
    api<LinkIssued>(`/coordinator/internships/${placementId}/industry-link`, { method: 'POST' }),
  weights: () => api<Weights>('/coordinator/evaluation-weights'),
  saveWeights: (internalWeight: number, industryWeight: number) =>
    api<Weights>('/coordinator/evaluation-weights', {
      method: 'PUT',
      ...json({ internalWeight, industryWeight }),
    }),

  // industry supervisor, no login: the token in the link is the credential
  portal: (token: string) => api<Portal>(`/public/industry/${encodeURIComponent(token)}`),
  verify: (token: string, entryId: number) =>
    api<Portal>(`/public/industry/${encodeURIComponent(token)}/entries/${entryId}/verify`, { method: 'POST' }),
  evaluate: (token: string, input: EvaluationInput) =>
    api<Portal>(`/public/industry/${encodeURIComponent(token)}/evaluation`, { method: 'POST', ...json(input) }),
};
