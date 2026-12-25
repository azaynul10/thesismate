import { api } from './client';
import { Phase } from './submissions';

export interface TestCase {
  id: number;
  title: string;
  steps: string;
  expectedResult: string;
  locked: boolean;
}

export interface Requirement {
  id: number;
  number: number;
  title: string;
  testCases: TestCase[];
}

export interface DemoCase {
  testCaseId: number;
  requirementNumber: number;
  requirementTitle: string;
  title: string;
  steps: string;
  expectedResult: string;
  passed: boolean | null;
  notes: string | null;
  markedByName: string | null;
}

export interface Demo {
  id: number;
  groupId: number;
  memberNames: string[];
  phase: Phase;
  releaseTag: string;
  releaseTitle: string;
  releaseVideoUrl: string;
  scheduledAt: string;
  location: string;
  status: 'SCHEDULED' | 'COMPLETED' | 'CANCELLED';
  totalCases: number;
  markedCases: number;
  passedCases: number;
  passRate: number | null;
  completedAt: string | null;
  completedByName: string | null;
  canMark: boolean;
  canCancel: boolean;
  cases: DemoCase[];
}

export interface AcceptanceOverview {
  groupId: number;
  applicable: boolean;
  canEdit: boolean;
  canSchedule: boolean;
  notice: string | null;
  releasedPhases: Phase[];
  requirements: Requirement[];
  demos: Demo[];
}

export interface TestCaseInput {
  title: string;
  steps: string;
  expectedResult: string;
}

const send = (method: string, body?: unknown) => ({ method, body: body === undefined ? undefined : JSON.stringify(body) });

export const acceptanceApi = {
  overview: (groupId: number) => api<AcceptanceOverview>(`/groups/${groupId}/acceptance-tests`),
  addRequirement: (groupId: number, title: string) =>
    api<Requirement>(`/groups/${groupId}/requirements`, send('POST', { title })),
  renameRequirement: (id: number, title: string) => api<void>(`/requirements/${id}`, send('PUT', { title })),
  deleteRequirement: (id: number) => api<void>(`/requirements/${id}`, send('DELETE')),
  addTestCase: (requirementId: number, input: TestCaseInput) =>
    api<TestCase>(`/requirements/${requirementId}/test-cases`, send('POST', input)),
  updateTestCase: (id: number, input: TestCaseInput) => api<TestCase>(`/test-cases/${id}`, send('PUT', input)),
  deleteTestCase: (id: number) => api<void>(`/test-cases/${id}`, send('DELETE')),
  schedule: (groupId: number, phase: Phase, scheduledAt: string, location: string) =>
    api<Demo>(`/groups/${groupId}/demos`, send('POST', { phase, scheduledAt, location })),
  myDemos: () => api<Demo[]>('/demos/mine'),
  cancelDemo: (id: number) => api<Demo>(`/demos/${id}/cancel`, send('POST')),
  mark: (demoId: number, testCaseId: number, passed: boolean, notes: string) =>
    api<Demo>(`/demos/${demoId}/results/${testCaseId}`, send('PUT', { passed, notes })),
  completeDemo: (id: number) => api<Demo>(`/demos/${id}/complete`, send('POST')),
};
