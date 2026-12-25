import { api } from './client';
import { Track } from './groups';
import { Phase } from './submissions';

export type { Phase };

export type Outcome = 'PROMOTED' | 'NOT_PROMOTED' | 'INCOMPLETE' | 'COMPLETED';

export const PHASE_NAMES: Record<Phase, string> = {
  PRE_THESIS_1: 'Pre-Thesis 1',
  PRE_THESIS_2: 'Pre-Thesis 2',
  FINAL: 'Final Defense',
};

export interface EvaluatedGroup {
  id: number;
  track: Track;
  semester: string;
  memberNames: string[];
}

export interface EvaluationResult {
  outcome: Outcome;
  averagePercent: number;
  releasedAt: string;
  criteria: { key: string; label: string; maxPoints: number; averagePoints: number }[];
  comments: string[];
}

export interface Panel {
  id: number;
  group: EvaluatedGroup;
  phase: Phase;
  attempt: number;
  createdAt: string;
  evaluators: { userId: number; fullName: string; submitted: boolean; totalPercent: number | null; convinced: boolean | null }[];
  result: EvaluationResult | null;
}

export interface CoordinatorEvaluations {
  minEvaluators: number;
  maxEvaluators: number;
  groups: { group: EvaluatedGroup; nextPhase: Phase | null; attempt: number; note: string | null; supervisorIds: number[] }[];
  evaluators: { id: number; fullName: string; role: string }[];
  panels: Panel[];
}

export interface Assignment {
  panelId: number;
  group: EvaluatedGroup;
  phase: Phase;
  attempt: number;
  rubric: { key: string; label: string; description: string; maxPoints: number }[];
  submitted: boolean;
  myPoints: Record<string, number> | null;
  convinced: boolean | null;
  comment: string | null;
  submittedCount: number;
  evaluatorCount: number;
  result: EvaluationResult | null;
}

export interface GroupEvaluation {
  panelId: number;
  group: EvaluatedGroup;
  phase: Phase;
  attempt: number;
  submittedCount: number;
  evaluatorCount: number;
  result: EvaluationResult | null;
}

const send = (method: string, body: unknown) => ({ method, body: JSON.stringify(body) });

export const evaluationsApi = {
  overview: () => api<CoordinatorEvaluations>('/coordinator/evaluation-panels'),
  create: (groupId: number, phase: Phase, evaluatorIds: number[]) =>
    api<Panel>('/coordinator/evaluation-panels', send('POST', { groupId, phase, evaluatorIds })),
  changeEvaluators: (panelId: number, evaluatorIds: number[]) =>
    api<Panel>(`/coordinator/evaluation-panels/${panelId}/evaluators`, send('PUT', { evaluatorIds })),
  mine: () => api<Assignment[]>('/evaluations/mine'),
  submit: (panelId: number, points: Record<string, number>, convinced: boolean, comment: string) =>
    api<Assignment>(`/evaluations/${panelId}/scores`, send('POST', { points, convinced, comment })),
  ofGroup: (groupId: number) => api<GroupEvaluation[]>(`/groups/${groupId}/evaluations`),
  supervised: () => api<GroupEvaluation[]>('/supervisor/evaluations'),
};
