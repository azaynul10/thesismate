import { api } from './client';
import { SupervisorRole } from './supervision';

export interface RateableSupervision {
  allocationId: number;
  supervisorId: number;
  supervisorName: string;
  role: SupervisorRole;
  semester: string;
  completed: boolean;
  alreadyRated: boolean;
  canRate: boolean;
  note: string;
}

export interface RatingSummary {
  supervisorId: number;
  supervisorName: string;
  ratingCount: number;
  averageScore: number | null;
  minimumForAverage: number;
  note: string;
  comments: { score: number; comment: string; createdAt: string }[];
}

export interface ModerationRow {
  id: number;
  supervisorId: number;
  supervisorName: string;
  studentId: number;
  studentName: string;
  score: number;
  comment: string | null;
  hidden: boolean;
  hiddenReason: string | null;
  hiddenByName: string | null;
  createdAt: string;
}

export const ratingsApi = {
  rateable: () => api<RateableSupervision[]>('/ratings/rateable'),
  rate: (allocationId: number, score: number, comment: string) =>
    api<RateableSupervision>('/ratings', {
      method: 'POST',
      body: JSON.stringify({ allocationId, score, comment }),
    }),
  summary: (supervisorId: number) => api<RatingSummary>(`/ratings/supervisors/${supervisorId}`),
  all: () => api<ModerationRow[]>('/coordinator/ratings'),
  hide: (ratingId: number, reason: string) =>
    api<ModerationRow>(`/coordinator/ratings/${ratingId}/hide`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    }),
};

export function stars(score: number): string {
  return '★'.repeat(score) + '☆'.repeat(5 - score);
}
