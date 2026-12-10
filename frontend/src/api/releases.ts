import { api } from './client';
import type { Phase } from './submissions';

// F23: GitHub repository, GitHub usernames and prototype releases of a Project group.

export interface ProjectRepository {
  repoUrl: string;
  ownerName: string;
  repoName: string;
  defaultBranch: string;
  linkedByName: string;
  verifiedAt: string;
}

export interface GithubAccount {
  userId: number;
  fullName: string;
  githubLogin: string | null;
}

export interface CommitSummary {
  githubLogin: string;
  memberName: string | null;
  commitCount: number;
  lastCommitAt: string | null;
}

export interface ProjectRelease {
  id: number;
  phase: Phase;
  tagName: string;
  tagCommitSha: string;
  tagUrl: string;
  title: string;
  releaseNotes: string;
  demoVideoUrl: string;
  publishedByName: string;
  publishedAt: string;
  commits: CommitSummary[];
}

export interface PhaseRelease {
  phase: Phase;
  canPublish: boolean;
  note: string;
  release: ProjectRelease | null;
}

export interface ReleaseOverview {
  repository: ProjectRepository | null;
  members: GithubAccount[];
  phases: PhaseRelease[];
}

export interface ReleaseForm {
  tagName: string;
  title: string;
  releaseNotes: string;
  demoVideoUrl: string;
}

const put = (body: unknown) => ({ method: 'PUT', body: JSON.stringify(body) });

export const releasesApi = {
  overview: (groupId: number) => api<ReleaseOverview>(`/groups/${groupId}/project-releases`),
  linkRepository: (groupId: number, repoUrl: string) =>
    api<ProjectRepository>(`/groups/${groupId}/project-repository`, put({ repoUrl })),
  saveGithubLogin: (groupId: number, githubLogin: string) =>
    api<GithubAccount>(`/groups/${groupId}/github-account`, put({ githubLogin })),
  publish: (groupId: number, phase: Phase, form: ReleaseForm) =>
    api<ProjectRelease>(`/groups/${groupId}/project-releases/${phase}`, put(form)),
};
