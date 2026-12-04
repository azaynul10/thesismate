import { FormEvent, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { Report, ReportVersion, reportsApi } from '../api/reports';
import { ReviewThread, reviewsApi } from '../api/reviews';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

// F12: review threads on a report version. Students and supervisors enter the group id, pick a version,
// and read or answer the threads. Only the supervisor can open, resolve or request a revision.
export default function ReviewPage({ user, authChecked }: Props) {
  const [groupId, setGroupId] = useState('');
  const [reports, setReports] = useState<Report[]>([]);
  const [version, setVersion] = useState<ReportVersion | null>(null);
  const [threads, setThreads] = useState<ReviewThread[]>([]);
  const [error, setError] = useState('');
  const [section, setSection] = useState('');
  const [page, setPage] = useState('');
  const [comment, setComment] = useState('');
  const [replies, setReplies] = useState<Record<number, string>>({});

  if (!authChecked) return null;
  if (!user || (user.role !== 'STUDENT' && user.role !== 'SUPERVISOR')) return <Navigate to="/login" replace />;
  const isSupervisor = user.role === 'SUPERVISOR';

  function fail(e: unknown) {
    setError(e instanceof ApiError ? e.message : 'Something went wrong');
  }

  async function loadReports(e: FormEvent) {
    e.preventDefault();
    setError('');
    setVersion(null);
    setThreads([]);
    try {
      setReports(await reportsApi.list(Number(groupId)));
    } catch (err) {
      setReports([]);
      fail(err);
    }
  }

  async function pickVersion(v: ReportVersion) {
    setError('');
    setVersion(v);
    try {
      setThreads(await reviewsApi.list(v.id));
    } catch (err) {
      fail(err);
    }
  }

  function replaceThread(t: ReviewThread) {
    setThreads((old) => old.map((x) => (x.id === t.id ? t : x)));
  }

  async function openThread(e: FormEvent) {
    e.preventDefault();
    if (!version) return;
    setError('');
    try {
      const t = await reviewsApi.open(version.id, {
        sectionLabel: section,
        pageNumber: page ? Number(page) : null,
        body: comment,
      });
      setThreads((old) => [...old, t]);
      setSection('');
      setPage('');
      setComment('');
    } catch (err) {
      fail(err);
    }
  }

  async function act(fn: () => Promise<ReviewThread>) {
    setError('');
    try {
      replaceThread(await fn());
      // A revision request changes the report status, so reload the list of reports too.
      if (groupId) setReports(await reportsApi.list(Number(groupId)));
    } catch (err) {
      fail(err);
    }
  }

  return (
    <>
      <h1 className="h3 mb-3">Report review</h1>
      {error && <div className="alert alert-danger" role="alert">{error}</div>}

      <form className="row g-2 mb-4" onSubmit={loadReports}>
        <div className="col-auto">
          <label htmlFor="groupId" className="visually-hidden">Group id</label>
          <input
            id="groupId"
            className="form-control"
            type="number"
            min={1}
            placeholder="Group id"
            value={groupId}
            onChange={(e) => setGroupId(e.target.value)}
            required
          />
        </div>
        <div className="col-auto">
          <button className="btn btn-primary" type="submit">Load reports</button>
        </div>
      </form>

      {reports.map((r) => (
        <div key={r.id} className="card mb-3">
          <div className="card-header d-flex justify-content-between">
            <span>{r.phase}</span>
            <span className="badge text-bg-light border text-dark">{r.status}</span>
          </div>
          <ul className="list-group list-group-flush">
            {r.versions.map((v) => (
              <li key={v.id} className="list-group-item d-flex justify-content-between align-items-center">
                <span>Version {v.versionNo} &middot; {v.originalName}</span>
                <button
                  type="button"
                  className={`btn btn-sm ${version?.id === v.id ? 'btn-primary' : 'btn-outline-primary'}`}
                  onClick={() => pickVersion(v)}
                >
                  Review comments
                </button>
              </li>
            ))}
          </ul>
        </div>
      ))}

      {version && (
        <section aria-label="Review threads">
          <h2 className="h5 mb-3">Version {version.versionNo}: threads</h2>

          {isSupervisor && (
            <form className="card card-body mb-3" onSubmit={openThread}>
              <div className="row g-2">
                <div className="col-md-6">
                  <input
                    className="form-control"
                    placeholder="Section (for example Methodology)"
                    maxLength={150}
                    value={section}
                    onChange={(e) => setSection(e.target.value)}
                    required
                  />
                </div>
                <div className="col-md-2">
                  <input
                    className="form-control"
                    type="number"
                    min={1}
                    placeholder="Page"
                    value={page}
                    onChange={(e) => setPage(e.target.value)}
                  />
                </div>
                <div className="col-12">
                  <textarea
                    className="form-control"
                    rows={2}
                    placeholder="Your comment"
                    maxLength={4000}
                    value={comment}
                    onChange={(e) => setComment(e.target.value)}
                    required
                  />
                </div>
                <div className="col-12">
                  <button className="btn btn-primary" type="submit">Open thread</button>
                </div>
              </div>
            </form>
          )}

          {threads.length === 0 && <p className="text-secondary">No review threads yet.</p>}

          {threads.map((t) => (
            <div key={t.id} className="card mb-3">
              <div className="card-header d-flex justify-content-between">
                <span>
                  {t.sectionLabel}
                  {t.pageNumber ? ` (page ${t.pageNumber})` : ''}
                </span>
                <span className="badge text-bg-light border text-dark">{t.status}</span>
              </div>
              <div className="card-body">
                {t.messages.map((m) => (
                  <p key={m.id} className="mb-2">
                    <strong>{m.authorName}</strong>{' '}
                    <span className="small text-secondary">{new Date(m.createdAt).toLocaleString()}</span>
                    <br />
                    {m.body}
                  </p>
                ))}

                {t.status !== 'RESOLVED' && (
                  <div className="input-group mt-3">
                    <input
                      className="form-control"
                      placeholder="Reply"
                      maxLength={4000}
                      value={replies[t.id] ?? ''}
                      onChange={(e) => setReplies({ ...replies, [t.id]: e.target.value })}
                    />
                    <button
                      type="button"
                      className="btn btn-outline-primary"
                      onClick={async () => {
                        await act(() => reviewsApi.reply(t.id, replies[t.id] ?? ''));
                        setReplies((old) => ({ ...old, [t.id]: '' }));
                      }}
                    >
                      Send
                    </button>
                  </div>
                )}

                {isSupervisor && t.status === 'OPEN' && (
                  <div className="d-flex gap-2 mt-3">
                    <button type="button" className="btn btn-success btn-sm" onClick={() => act(() => reviewsApi.resolve(t.id))}>
                      Resolve
                    </button>
                    <button
                      type="button"
                      className="btn btn-warning btn-sm"
                      onClick={() => act(() => reviewsApi.requestRevision(t.id))}
                    >
                      Request revision
                    </button>
                  </div>
                )}
              </div>
            </div>
          ))}
        </section>
      )}
    </>
  );
}
