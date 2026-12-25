import { api } from './client';
import { Track } from './groups';

export interface Analytics {
  semester: string;
  generatedAt: string;
  totals: {
    activeGroups: number;
    students: number;
    unmatchedGroups: number;
    overdueMilestones: number;
    averageCompletion: number | null;
  };
  workload: {
    supervisorId: number;
    supervisorName: string;
    capacity: number;
    usedSlots: number;
    completedGroups: number;
    usedPercent: number | null;
  }[];
  unmatched: { groupId: number; track: Track; memberNames: string[]; createdOn: string; openRequests: number }[];
  approvals: { label: string; approved: number; declined: number; waiting: number; ratePercent: number | null }[];
  tracks: {
    track: Track;
    groups: number;
    matchedGroups: number;
    averageCompletion: number | null;
    overdueMilestones: number;
    overdueTasks: number;
    passedPreThesis1: number;
    passedPreThesis2: number;
    passedFinal: number;
  }[];
  overdue: { groupId: number; track: Track; milestone: string; dueDate: string; daysOverdue: number }[];
}

export const analyticsApi = {
  semesters: () => api<string[]>('/coordinator/analytics/semesters'),
  get: (semester: string) => api<Analytics>(`/coordinator/analytics?semester=${encodeURIComponent(semester)}`),
  pdfUrl: (semester: string) => `/api/coordinator/analytics/pdf?semester=${encodeURIComponent(semester)}`,
};
