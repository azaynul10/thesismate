import { FormEvent, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { PhaseRelease, ReleaseForm, ReleaseOverview, releasesApi } from '../api/releases';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

const emptyForm: ReleaseForm = { tagName: '', title: '', releaseNotes: '', demoVideoUrl: '' };

// F23: the GitHub repository, GitHub usernames and one prototype release per phase of a Project group.
// The group id is typed in, like on the Review page. Only members can change things; supervisors read.
export default function ReleasesPage({ user, authChecked }: Props) {
  const [groupInput, setGroupInput] = useState('');
  const [groupId, setGroupId] = useState<number | null>(null);
  const [overview, setOverview] = useState<ReleaseOverview | null>(null);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [repoUrl, setRepoUrl] = useState('');
  const [login, setLogin] = useState('');
  const [forms, setForms] = useState<Record<string, ReleaseForm>>({});

  if (!authChecked) return null;
  if (!user) return <Navigate to="/login" replace />;
  const isStudent = user.role === 'STUDENT';

  function fail(e: unknown) {
    setMessage('');
    setError(e instanceof ApiError ? e.message : 'Something went wrong');
  }

  async function reload(id: number) {
    setOverview(await releasesApi.overview(id));
  }

  async function load(e: FormEvent) {
    e.preventDefault();
    setError('');
    setMessage('');
    const id = Number(groupInput);
    try {
      await reload(id);
      setGroupId(id);
    } catch (err) {
      setOverview(null);
      setGroupId(null);
      fail(err);
    }
  }

  async function run(action: () => Promise<unknown>, done: string) {
    if (groupId === null) return;
    setError('');
    try {
      await action();
      await reload(groupId);
      setMessage(done);
    } catch (err) {
      fail(err);
    }
  }

  function formFor(p: PhaseRelease): ReleaseForm {
    if (forms[p.phase]) return forms[p.phase];
    if (p.release) {
      return {
        tagName: p.release.tagName,
        title: p.release.title,
        releaseNotes: p.release.releaseNotes,
        demoVideoUrl: p.release.demoVideoUrl,
      };
    }
    return emptyForm;
  }

  function setField(p: PhaseRelease, field: keyof ReleaseForm, value: string) {
    setForms({ ...forms, [p.phase]: { ...formFor(p), [field]: value } });
  }

  return (
    <>
      <h1 className="h3 mb-3">Project releases</h1>
      {error && <div className="alert alert-danger" role="alert">{error}</div>}
      {message && <div className="alert alert-success" role="status">{message}</div>}

      <form className="row g-2 mb-4" onSubmit={load}>
        <div className="col-auto">
          <label htmlFor="groupId" className="visually-hidden">Group id</label>
          <input
            id="groupId"
            className="form-control"
            type="number"
            min={1}
            placeholder="Group id"
            value={groupInput}
            onChange={(e) => setGroupInput(e.target.value)}
            required
          />
        </div>
        <div className="col-auto">
          <button className="btn btn-primary" type="submit">Load</button>
        </div>
      </form>

      {overview && groupId !== null && (
        <>
          <section className="card mb-4" aria-label="GitHub repository">
            <div className="card-header">GitHub repository</div>
            <div className="card-body">
              {overview.repository ? (
                <p className="mb-2">
                  <a href={overview.repository.repoUrl} target="_blank" rel="noreferrer">
                    {overview.repository.ownerName}/{overview.repository.repoName}
                  </a>{' '}
                  <span className="small text-secondary">
                    (default branch {overview.repository.defaultBranch}, linked by {overview.repository.linkedByName})
                  </span>
                </p>
              ) : (
                <p className="text-secondary">No repository linked yet.</p>
              )}
              {isStudent && (
                <form
                  className="input-group"
                  onSubmit={(e) => {
                    e.preventDefault();
                    run(() => releasesApi.linkRepository(groupId, repoUrl), 'Repository linked');
                  }}
                >
                  <input
                    className="form-control"
                    placeholder="https://github.com/owner/repository"
                    value={repoUrl}
                    onChange={(e) => setRepoUrl(e.target.value)}
                    required
                  />
                  <button className="btn btn-outline-primary" type="submit">
                    {overview.repository ? 'Change' : 'Link'}
                  </button>
                </form>
              )}
            </div>
          </section>

          <section className="card mb-4" aria-label="GitHub usernames">
            <div className="card-header">GitHub usernames of the members</div>
            <ul className="list-group list-group-flush">
              {overview.members.map((m) => (
                <li key={m.userId} className="list-group-item d-flex justify-content-between">
                  <span>{m.fullName}</span>
                  <span className="text-secondary">{m.githubLogin ?? 'not set'}</span>
                </li>
              ))}
            </ul>
            {isStudent && (
              <form
                className="card-body input-group"
                onSubmit={(e) => {
                  e.preventDefault();
                  run(() => releasesApi.saveGithubLogin(groupId, login), 'GitHub username saved');
                }}
              >
                <input
                  className="form-control"
                  placeholder="Your GitHub username"
                  maxLength={39}
                  value={login}
                  onChange={(e) => setLogin(e.target.value)}
                  required
                />
                <button className="btn btn-outline-primary" type="submit">Save</button>
              </form>
            )}
          </section>

          {overview.phases.map((p) => {
            const f = formFor(p);
            return (
              <section key={p.phase} className="card mb-4" aria-label={`Release ${p.phase}`}>
                <div className="card-header d-flex justify-content-between">
                  <span>{p.phase}</span>
                  <span className="small text-secondary">{p.note}</span>
                </div>
                <div className="card-body">
                  {p.release && (
                    <div className="mb-3">
                      <p className="mb-1">
                        <strong>{p.release.title}</strong> &middot;{' '}
                        <a href={p.release.tagUrl} target="_blank" rel="noreferrer">{p.release.tagName}</a>{' '}
                        <span className="small text-secondary">({p.release.tagCommitSha.slice(0, 7)})</span>
                      </p>
                      <p className="mb-1" style={{ whiteSpace: 'pre-wrap' }}>{p.release.releaseNotes}</p>
                      <p className="mb-2">
                        <a href={p.release.demoVideoUrl} target="_blank" rel="noreferrer">Demo video</a>
                      </p>
                      <table className="table table-sm">
                        <thead>
                          <tr>
                            <th>GitHub user</th>
                            <th>Member</th>
                            <th>Commits</th>
                          </tr>
                        </thead>
                        <tbody>
                          {p.release.commits.map((c) => (
                            <tr key={c.githubLogin}>
                              <td>{c.githubLogin}</td>
                              <td>{c.memberName ?? 'not a member'}</td>
                              <td>{c.commitCount}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}

                  {p.canPublish && (
                    <form
                      onSubmit={(e) => {
                        e.preventDefault();
                        run(() => releasesApi.publish(groupId, p.phase, f), p.release ? 'Release updated' : 'Release published');
                      }}
                    >
                      <div className="row g-2">
                        <div className="col-md-4">
                          <input
                            className="form-control"
                            placeholder="Git tag (for example v1.0)"
                            maxLength={100}
                            value={f.tagName}
                            onChange={(e) => setField(p, 'tagName', e.target.value)}
                            required
                          />
                        </div>
                        <div className="col-md-8">
                          <input
                            className="form-control"
                            placeholder="Title"
                            maxLength={150}
                            value={f.title}
                            onChange={(e) => setField(p, 'title', e.target.value)}
                            required
                          />
                        </div>
                        <div className="col-12">
                          <textarea
                            className="form-control"
                            rows={3}
                            placeholder="Release notes"
                            value={f.releaseNotes}
                            onChange={(e) => setField(p, 'releaseNotes', e.target.value)}
                            required
                          />
                        </div>
                        <div className="col-12">
                          <input
                            className="form-control"
                            type="url"
                            placeholder="Demo video link (https://...)"
                            maxLength={500}
                            value={f.demoVideoUrl}
                            onChange={(e) => setField(p, 'demoVideoUrl', e.target.value)}
                            required
                          />
                        </div>
                        <div className="col-12">
                          <button className="btn btn-primary" type="submit">
                            {p.release ? 'Update release' : 'Publish release'}
                          </button>
                        </div>
                      </div>
                    </form>
                  )}
                </div>
              </section>
            );
          })}
        </>
      )}
    </>
  );
}
