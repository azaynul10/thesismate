import { api } from './client';
import { Track } from './groups';

// F9: milestone-based peer contribution evaluation

export const CRITERIA = [
  { key: 'contribution', label: 'Contribution', hint: 'Share of the work they carried' },
  { key: 'reliability', label: 'Reliability', hint: 'Meets deadlines and commitments' },
  { key: 'communication', label: 'Communication', hint: 'Keeps the group informed, responds on time' },
  { key: 'quality', label: 'Quality of work', hint: 'Care and correctness of what they deliver' },
] as const;

export type CriterionKey = (typeof CRITERIA)[number]['key'];

export const SCORE_LABELS: Record<number, string> = {
  1: '1 - Poor',
  2: '2 - Weak',
  3: '3 - Fair',
  4: '4 - Good',
  5: '5 - Excellent',
};

export interface RatingInput {
  rateeId: number;
  contribution: number;
  reliability: number;
  communication: number;
  quality: number;
}

export interface TeammateStatus {
  userId: number;
  fullName: string;
  studentId: string | null;
  rated: boolean;
}

export interface RoundView {
  milestoneId: number;
  title: string;
  dueDate: string | null;
  completed: boolean;
  open: boolean;
  canRate: boolean;
  note: string | null;
  teammates: TeammateStatus[];
}

export interface PeerEvaluationView {
  groupId: number;
  memberCount: number;
  enabled: boolean;
  rounds: RoundView[];
}

export interface StudentResult {
  userId: number;
  fullName: string;
  studentId: string | null;
  raters: number;
  hidden: boolean;
  average: number | null;
  contribution: number | null;
  reliability: number | null;
  communication: number | null;
  quality: number | null;
  flagged: boolean;
}

export interface MilestoneResult {
  milestoneId: number;
  title: string;
  dueDate: string | null;
  raterCount: number;
  memberCount: number;
  students: StudentResult[];
}

export interface GroupResult {
  groupId: number;
  track: Track;
  semester: string;
  memberCount: number;
  requiredRaters: number;
  flaggedCount: number;
  overall: StudentResult[];
  milestones: MilestoneResult[];
}

export const LOW_AVERAGE = 2.5;

export function formatScore(value: number | null): string {
  return value === null ? '-' : value.toFixed(2);
}

export const peerEvaluationApi = {
  mine: (groupId: number) => api<PeerEvaluationView>(`/groups/${groupId}/peer-evaluation`),
  submit: (milestoneId: number, ratings: RatingInput[]) =>
    api<RoundView>(`/milestones/${milestoneId}/peer-ratings`, {
      method: 'POST',
      body: JSON.stringify({ ratings }),
    }),
  forSupervisor: () => api<GroupResult[]>('/supervisor/peer-evaluation'),
};
