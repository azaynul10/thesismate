import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import {
  Logbook,
  LogbookWeek,
  WEEK_STATE_CLASS,
  WEEK_STATE_LABEL,
  formatDate,
  internshipApi,
} from '../api/internship';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

export default function LogbookPage({ user, authChecked }: Props) {
  const [logbook, setLogbook] = useState<Logbook | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [editing, setEditing] = useState<number | null>(null);
  const [tasks, setTasks] = useState('');
  const [hours, setHours] = useState('40');
  const [learning, setLearning] = useState('');

  const isStudent = user?.role === 'STUDENT';

  const load = useCallback(async () => {
    try {
      setLogbook(await internshipApi.myLogbook());
      setError(null);
    } catch (e) {
      setLogbook(null);
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (isStudent) void load();
  }, [isStudent, load]);

  function startEditing(week: LogbookWeek) {
    setEditing(week.weekNumber);
    setTasks(week.tasks ?? '');
    setHours(week.hours === null ? '40' : String(week.hours));
    setLearning(week.learning ?? '');
    setError(null);
    setNotice(null);
  }

  async function handleSave(e: FormEvent) {
    e.preventDefault();
    if (editing === null) return;
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await internshipApi.saveWeek(editing, { tasks: tasks.trim(), hours: Number(hours), learning: learning.trim() });
      setNotice(`Week ${editing} saved.`);
      setEditing(null);
      await load();
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  async function handleSendLink() {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const sent = await internshipApi.sendMyLink();
      setNotice(
        `A verification link was sent to ${sent.sentTo}. It is valid until ${new Date(sent.expiresAt).toLocaleString()}.`,
      );
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isStudent) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Internship logbook</h1>
        <p className="text-secondary mb-0">This page is for students. Your role is {user.role}.</p>
      </div>
    );
  }

  return (
    <div className="d-flex flex-column gap-3">
      <h1 className="h3 mb-0">Internship logbook</h1>
      <div aria-live="polite">
        {error && <div className="alert alert-danger mb-0" role="alert">{error}</div>}
        {notice && <div className="alert alert-success mb-0">{notice}</div>}
      </div>

      {loading ? (
        <p className="text-secondary">Loading...</p>
      ) : !logbook ? (
        <div className="tm-card p-4 text-secondary">
          The logbook opens once the Chairperson approves your placement.
        </div>
      ) : (
        <>
          <section className="tm-card p-3">
            <div className="d-flex flex-wrap justify-content-between gap-2">
              <div>
                <h2 className="h5 mb-1">{logbook.companyName}</h2>
                <div className="text-secondary small">
                  {logbook.jobRole} &middot; {formatDate(logbook.startDate)} to {formatDate(logbook.endDate)} &middot;{' '}
                  {logbook.totalWeeks} weeks
                </div>
                <div className="small mt-1">
                  Industry supervisor: {logbook.industrySupervisorName} ({logbook.industrySupervisorEmailMasked})
                </div>
              </div>
              <div>
                <button type="button" className="btn btn-outline-primary btn-sm" disabled={busy}
                        onClick={() => void handleSendLink()}>
                  Send verification link
                </button>
              </div>
            </div>
            <p className="small text-secondary mb-0 mt-2">
              Your industry supervisor verifies each week through a secure link sent to their email. The link
              expires after 7 days, and you can send a new one. A verified week is locked.
            </p>
          </section>

          <div className={`alert ${logbook.defenseGate.open ? 'alert-success' : 'alert-warning'} mb-0`}>
            <strong>Final defense:</strong> {logbook.defenseGate.message}
          </div>

          {logbook.weeks.map((week) => (
            <article key={week.weekNumber} className="tm-card p-3">
              <div className="d-flex flex-wrap justify-content-between gap-2">
                <div>
                  <strong>Week {week.weekNumber}</strong>{' '}
                  <span className="text-secondary small">
                    {formatDate(week.startDate)} to {formatDate(week.endDate)}
                  </span>
                </div>
                <div className="d-flex gap-2 align-items-start">
                  {week.flagged && <span className="badge text-bg-danger">Not verified in time</span>}
                  <span className={`badge ${WEEK_STATE_CLASS[week.state]}`}>{WEEK_STATE_LABEL[week.state]}</span>
                </div>
              </div>

              {editing !== week.weekNumber && week.tasks !== null && (
                <div className="mt-2 small">
                  <div><strong>Tasks:</strong> <span style={{ whiteSpace: 'pre-wrap' }}>{week.tasks}</span></div>
                  <div><strong>Hours:</strong> {week.hours}</div>
                  <div><strong>Learning:</strong> <span style={{ whiteSpace: 'pre-wrap' }}>{week.learning}</span></div>
                  {week.verifiedAt && (
                    <div className="text-secondary mt-1">
                      Verified on {new Date(week.verifiedAt).toLocaleString()}
                    </div>
                  )}
                </div>
              )}

              {week.editable && editing !== week.weekNumber && (
                <button type="button" className="btn btn-primary btn-sm mt-2" disabled={busy}
                        onClick={() => startEditing(week)}>
                  {week.tasks === null ? 'Write this week' : 'Edit'}
                </button>
              )}

              {editing === week.weekNumber && (
                <form className="mt-2" onSubmit={(e) => void handleSave(e)}>
                  <label htmlFor={`tasks-${week.weekNumber}`} className="form-label small">Tasks you did</label>
                  <textarea id={`tasks-${week.weekNumber}`} className="form-control form-control-sm mb-2" rows={3}
                            maxLength={3000} value={tasks} onChange={(e) => setTasks(e.target.value)} required />
                  <label htmlFor={`hours-${week.weekNumber}`} className="form-label small">Hours worked</label>
                  <input id={`hours-${week.weekNumber}`} type="number" min={1} max={80}
                         className="form-control form-control-sm mb-2" style={{ maxWidth: '8rem' }}
                         value={hours} onChange={(e) => setHours(e.target.value)} required />
                  <label htmlFor={`learning-${week.weekNumber}`} className="form-label small">What you learned</label>
                  <textarea id={`learning-${week.weekNumber}`} className="form-control form-control-sm mb-2" rows={3}
                            maxLength={3000} value={learning} onChange={(e) => setLearning(e.target.value)} required />
                  <div className="d-flex gap-2">
                    <button type="submit" className="btn btn-primary btn-sm"
                            disabled={busy || !tasks.trim() || !learning.trim()}>
                      Save week {week.weekNumber}
                    </button>
                    <button type="button" className="btn btn-outline-secondary btn-sm" disabled={busy}
                            onClick={() => setEditing(null)}>
                      Cancel
                    </button>
                  </div>
                </form>
              )}
            </article>
          ))}
        </>
      )}
    </div>
  );
}
