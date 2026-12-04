import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { TRACK_LABELS, Track } from '../api/groups';
import { TOPIC_STATUS_CLASS, TOPIC_STATUS_LABEL, TopicPost, topicsApi } from '../api/topics';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

const SEMESTERS = ['Spring 2027', 'Fall 2026', 'Summer 2027'];

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

export default function TopicBoardPage({ user, authChecked }: Props) {
  const [semester, setSemester] = useState('Spring 2027');
  const [track, setTrack] = useState<Track | ''>('');
  const [openOnly, setOpenOnly] = useState(false);
  const [posts, setPosts] = useState<TopicPost[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [applyingId, setApplyingId] = useState<number | null>(null);
  const [pitch, setPitch] = useState('');

  const isStudent = user?.role === 'STUDENT';

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setPosts(await topicsApi.board(semester, track, openOnly));
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, [semester, track, openOnly]);

  useEffect(() => {
    if (user) void load();
  }, [user, load]);

  async function handleApply(e: FormEvent, post: TopicPost) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await topicsApi.apply(post.id, pitch.trim());
      setNotice(`Application sent to ${post.supervisorName}. Track it on the Supervision page.`);
      setApplyingId(null);
      setPitch('');
      await load();
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;

  return (
    <div className="d-flex flex-column gap-3">
      <div>
        <h1 className="h3 mb-1">Topic &amp; Idea Board</h1>
        <p className="text-secondary mb-0">
          Thesis topics and project ideas published by supervisors. Your group leader can apply to an open post.
        </p>
      </div>

      <div className="tm-card p-3">
        <div className="row g-3 align-items-end">
          <div className="col-sm-4">
            <label htmlFor="topic-semester" className="form-label small mb-1">Semester</label>
            <select id="topic-semester" className="form-select form-select-sm" value={semester}
                    onChange={(e) => setSemester(e.target.value)}>
              {SEMESTERS.map((s) => <option key={s} value={s}>{s}</option>)}
            </select>
          </div>
          <div className="col-sm-4">
            <label htmlFor="topic-track" className="form-label small mb-1">Track</label>
            <select id="topic-track" className="form-select form-select-sm" value={track}
                    onChange={(e) => setTrack(e.target.value as Track | '')}>
              <option value="">Thesis and Project</option>
              <option value="THESIS">Thesis topics</option>
              <option value="PROJECT">Project ideas</option>
            </select>
          </div>
          <div className="col-sm-4">
            <div className="form-check">
              <input id="topic-open-only" type="checkbox" className="form-check-input" checked={openOnly}
                     onChange={(e) => setOpenOnly(e.target.checked)} />
              <label htmlFor="topic-open-only" className="form-check-label small">Only open posts</label>
            </div>
          </div>
        </div>
      </div>

      <div aria-live="polite">
        {error && <div className="alert alert-danger mb-0" role="alert">{error}</div>}
        {notice && (
          <div className="alert alert-success mb-0">
            {notice} <Link to="/groups/supervision">Open Supervision</Link>
          </div>
        )}
      </div>

      {loading ? (
        <p className="text-secondary">Loading...</p>
      ) : posts.length === 0 ? (
        <div className="tm-card p-4 text-center text-secondary">No posts for these filters.</div>
      ) : (
        posts.map((p) => {
          const canApply = isStudent && p.applyBlockers !== null && p.applyBlockers.length === 0;
          return (
            <article key={p.id} className="tm-card p-4">
              <div className="d-flex flex-wrap justify-content-between align-items-start gap-2">
                <div>
                  <h2 className="h5 mb-1">{p.title}</h2>
                  <div className="small text-secondary">
                    {p.track === 'THESIS' ? 'Thesis topic' : 'Project idea'} by <strong>{p.supervisorName}</strong>
                    {' '}&middot; {TRACK_LABELS[p.track]} &middot; {p.semester}
                  </div>
                </div>
                <span className={`badge ${TOPIC_STATUS_CLASS[p.status]}`}>{TOPIC_STATUS_LABEL[p.status]}</span>
              </div>

              <p className="mt-3 mb-2" style={{ whiteSpace: 'pre-wrap' }}>{p.problemStatement}</p>
              {p.prerequisites && (
                <p className="small mb-2"><strong>Prerequisites:</strong> {p.prerequisites}</p>
              )}
              <div className="small text-secondary">
                {p.remainingPositions} of {p.positions} position{p.positions === 1 ? '' : 's'} left
                {' '}&middot; apply by {new Date(p.deadline + 'T00:00:00').toLocaleDateString()}
              </div>

              {isStudent && p.applyBlockers && p.applyBlockers.length > 0 && (
                <ul className="small text-danger mt-2 mb-0">
                  {p.applyBlockers.map((b) => <li key={b}>{b}</li>)}
                </ul>
              )}

              {canApply && applyingId !== p.id && (
                <button type="button" className="btn btn-primary btn-sm mt-3"
                        onClick={() => { setApplyingId(p.id); setPitch(''); }}>
                  Apply with my group
                </button>
              )}

              {canApply && applyingId === p.id && (
                <form className="mt-3" onSubmit={(e) => void handleApply(e, p)}>
                  <label htmlFor={`pitch-${p.id}`} className="form-label small">
                    Why your group fits this topic
                  </label>
                  <textarea id={`pitch-${p.id}`} className="form-control mb-2" rows={3} maxLength={2000}
                            value={pitch} onChange={(e) => setPitch(e.target.value)} required />
                  <div className="d-flex gap-2">
                    <button type="submit" className="btn btn-primary btn-sm" disabled={busy || !pitch.trim()}>
                      Send application
                    </button>
                    <button type="button" className="btn btn-outline-secondary btn-sm" disabled={busy}
                            onClick={() => setApplyingId(null)}>
                      Cancel
                    </button>
                  </div>
                </form>
              )}
            </article>
          );
        })
      )}
    </div>
  );
}
