import { api } from './client';
import { Track } from './groups';

export interface ScorePart {
  factor: string;
  weight: number;
  value: number;
  points: number;
  explanation: string;
}

export interface SupervisorMatch {
  rank: number;
  supervisorId: number;
  profileId: number;
  fullName: string;
  officeRoom: string | null;
  researchAreas: string[];
  matchedInterests: string[];
  capacity: number;
  remainingSlots: number;
  pendingRequests: number;
  score: number;
  breakdown: ScorePart[];
}

export interface MatchResult {
  groupId: number;
  track: Track;
  semester: string;
  interests: string[];
  formula: string;
  ranked: SupervisorMatch[];
  excluded: { supervisorId: number; fullName: string; reason: string }[];
}

export const matchingApi = {
  matches: (groupId: number, interests: string[]) => {
    const params = new URLSearchParams();
    if (interests.length > 0) params.set('interests', interests.join(','));
    const query = params.toString();
    return api<MatchResult>(`/groups/${groupId}/matches${query ? `?${query}` : ''}`);
  },
};
