import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { TRACK_LABELS, Track } from '../api/groups';
import { TOPIC_STATUS_CLASS, TOPIC_STATUS_LABEL, TopicPost, TopicPostInput, topicsApi } from '../api/topics';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

const SEMESTERS = ['Spring 2027', 'Fall 2026', 'Summer 2027'];

const EMPTY: TopicPostInput = {
  track: 'THESIS',
  semester: 'Spring 2027',
  title: '',
  problemStatement: '',
  prerequisites: '',
  positions: 1,
  deadline: '',
};

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

export default function MyTopicPostsPage({ user, authChecked }: Props) {
  const [posts, setPosts] = useState<TopicPost[]>([]);
  const [form, setForm] = useState<TopicPostInput>(EMPTY);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const isSupervisor = user?.role === 'SUPERVISOR';

  const load = useCallback(async () => {
    try {
      setPosts(await topicsApi.mine());
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (isSupervisor) void load();
  }, [isSupervisor, load]);

  function set<K extends keyof TopicPostInput>(key: K, value: TopicPostInput[K]) {
    setForm((f) => ({ ...f, [key]: value }));
  }

  function startEdit(p: TopicPost) {
    setEditingId(p.id);
    setFieldErrors({});
    setForm({
      track: p.track,
      semester: p.semester,
      title: p.title,
      problemStatement: p.problemStatement,
      prerequisites: p.prerequisites ?? '',
      positions: p.positions,
      deadline: p.deadline,
    });
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  function resetForm() {
    setEditingId(null);
    setForm(EMPTY);
    setFieldErrors({});
  }

  async function run(action: () => Promise<unknown>, success: string) {
    setBusy(true);
    setError(null);
    setNotice(null);
    setFieldErrors({});
    try {
      await action();
      setNotice(success);
      await load();
      return true;
    } catch (e) {
      setError(messageOf(e));
      if (e instanceof ApiError) setFieldErrors(e.fieldErrors);
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    const ok = editingId === null
      ? await run(() => topicsApi.create(form), 'Post published on the board.')
      : await run(() => topicsApi.update(editingId, form), 'Post updated.');
    if (ok) resetForm();
  }

  function handleClose(p: TopicPost) {
    if (window.confirm(`Close "${p.title}"? Pending applications will be withdrawn.`)) {
      void run(() => topicsApi.close(p.id), 'Post closed.');
    }
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isSupervisor) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">My topics</h1>
        <p className="text-secondary mb-0">This page is for supervisors. Your role is {user.role}.</p>
      </div>
    );
  }

  const invalid = (name: string) => (fieldErrors[name] ? 'is-invalid' : '');

  return (
    <div className="d-flex flex-column gap-4">
      <h1 className="h3 mb-0">My topics &amp; project ideas</h1>

      <div aria-live="polite">
        {error && <div className="alert alert-danger mb-0" role="alert">{error}</div>}
        {notice && <div className="alert alert-success mb-0">{notice}</div>}
      </div>

      <form onSubmit={(e) => void handleSubmit(e)} className="tm-card p-4" noValidate>
        <h2 className="h5 mb-3">{editingId === null ? 'Publish a new post' : 'Edit post'}</h2>
        <div className="row g-3">
          <div className="col-sm-4">
            <label htmlFor="tp-track" className="form-label">Track</label>
            <select id="tp-track" className="form-select" value={form.track} disabled={editingId !== null}
                    onChange={(e) => set('track', e.target.value as Track)}>
              <option value="THESIS">Thesis topic</option>
              <option value="PROJECT">Project idea</option>
            </select>
          </div>
          <div className="col-sm-4">
            <label htmlFor="tp-semester" className="form-label">Semester</label>
            <select id="tp-semester" className="form-select" value={form.semester} disabled={editingId !== null}
                    onChange={(e) => set('semester', e.target.value)}>
              {SEMESTERS.map((s) => <option key={s} value={s}>{s}</option>)}
            </select>
          </div>
          <div className="col-sm-2">
            <label htmlFor="tp-positions" className="form-label">Positions</label>
            <input id="tp-positions" type="number" min={1} max={10} className={`form-control ${invalid('positions')}`}
                   value={form.positions} onChange={(e) => set('positions', Number(e.target.value))} />
            <div className="invalid-feedback">{fieldErrors.positions}</div>
          </div>
          <div className="col-sm-2">
            <label htmlFor="tp-deadline" className="form-label">Apply by</label>
            <input id="tp-deadline" type="date" className={`form-control ${invalid('deadline')}`}
                   value={form.deadline} onChange={(e) => set('deadline', e.target.value)} />
            <div className="invalid-feedback">{fieldErrors.deadline}</div>
          </div>
          <div className="col-12">
            <label htmlFor="tp-title" className="form-label">Title</label>
            <input id="tp-title" className={`form-control ${invalid('title')}`} maxLength={200}
                   value={form.title} onChange={(e) => set('title', e.target.value)} />
            <div className="invalid-feedback">{fieldErrors.title}</div>
          </div>
          <div className="col-12">
            <label htmlFor="tp-problem" className="form-label">Problem statement</label>
            <textarea id="tp-problem" rows={4} className={`form-control ${invalid('problemStatement')}`}
                      maxLength={4000} value={form.problemStatement}
                      onChange={(e) => set('problemStatement', e.target.value)} />
            <div className="invalid-feedback">{fieldErrors.problemStatement}</div>
          </div>
          <div className="col-12">
            <label htmlFor="tp-prereq" className="form-label">Prerequisites (optional)</label>
            <input id="tp-prereq" className="form-control" maxLength={2000} placeholder="e.g. Python, basic ML"
                   value={form.prerequisites} onChange={(e) => set('prerequisites', e.target.value)} />
          </div>
        </div>
        <div className="d-flex gap-2 mt-3">
          <button type="submit" className="btn btn-primary" disabled={busy}>
            {editingId === null ? 'Publish' : 'Save changes'}
          </button>
          {editingId !== null && (
            <button type="button" className="btn btn-outline-secondary" disabled={busy} onClick={resetForm}>
              Cancel
            </button>
          )}
        </div>
      </form>

      <section className="d-flex flex-column gap-3">
        <h2 className="h5 mb-0">My posts ({posts.length})</h2>
        {loading ? (
          <p className="text-secondary">Loading...</p>
        ) : posts.length === 0 ? (
          <p className="text-secondary">You have not published anything yet.</p>
        ) : (
          posts.map((p) => (
            <article key={p.id} className="tm-card p-3">
              <div className="d-flex flex-wrap justify-content-between align-items-start gap-2">
                <div>
                  <strong>{p.title}</strong>
                  <div className="small text-secondary">
                    {TRACK_LABELS[p.track]} &middot; {p.semester} &middot; apply by{' '}
                    {new Date(p.deadline + 'T00:00:00').toLocaleDateString()}
                  </div>
                </div>
                <span className={`badge ${TOPIC_STATUS_CLASS[p.status]}`}>{TOPIC_STATUS_LABEL[p.status]}</span>
              </div>
              <div className="small mt-2">
                {p.acceptedGroups} of {p.positions} accepted &middot; {p.pendingApplications} pending application
                {p.pendingApplications === 1 ? '' : 's'} (decide them under Requests)
              </div>
              {p.status !== 'CLOSED' && (
                <div className="d-flex gap-2 mt-2">
                  <button type="button" className="btn btn-outline-primary btn-sm" disabled={busy}
                          onClick={() => startEdit(p)}>
                    Edit
                  </button>
                  <button type="button" className="btn btn-outline-danger btn-sm" disabled={busy}
                          onClick={() => handleClose(p)}>
                    Close post
                  </button>
                </div>
              )}
            </article>
          ))
        )}
      </section>
    </div>
  );
}
