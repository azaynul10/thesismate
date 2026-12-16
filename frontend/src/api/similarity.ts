import { api } from './client';
import { Track } from './groups';

// F14: research topic similarity check and topic registration.

export type MatchLevel = 'HIGH' | 'MEDIUM' | 'LOW';
export type MatchSource = 'REGISTERED_TOPIC' | 'TOPIC_POST';

export interface SimilarMatch {
  source: MatchSource;
  title: string;
  excerpt: string;
  track: Track;
  semester: string;
  scorePercent: number;
  level: MatchLevel;
}

export interface SimilarityResult {
  matches: SimilarMatch[];
  warning: boolean;
  comparedWith: number;
}

export interface RegisteredTopic {
  id: number;
  groupId: number;
  title: string;
  abstractText: string;
  updatedAt: string;
}

export interface TopicRegistrationResult {
  topic: RegisteredTopic;
  similarity: SimilarityResult;
}

export interface TopicInput {
  title: string;
  abstractText: string;
}

export const LEVEL_CLASS: Record<MatchLevel, string> = {
  HIGH: 'text-bg-danger',
  MEDIUM: 'text-bg-warning',
  LOW: 'text-bg-secondary',
};

export const SOURCE_LABEL: Record<MatchSource, string> = {
  REGISTERED_TOPIC: "Another group's registered topic",
  TOPIC_POST: 'Supervisor topic post',
};

const body = (method: string, data: TopicInput) => ({
  method,
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify(data),
});

export const similarityApi = {
  check: (data: TopicInput) => api<SimilarityResult>('/topic-similarity/check', body('POST', data)),
  mine: () => api<RegisteredTopic | undefined>('/registered-topic'),
  register: (data: TopicInput) => api<TopicRegistrationResult>('/registered-topic', body('PUT', data)),
};
