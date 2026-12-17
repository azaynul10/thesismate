import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import {
  InternshipSummary,
  Logbook,
  WEEK_STATE_CLASS,
  WEEK_STATE_LABEL,
  formatDate,
  formatMark,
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

export default function SupervisorInternshipsPage({ user, authChecked }: Props) {
  const [rows, setRows] = useState<InternshipSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [shownLink, setShownLink] = useState<{ studentName: string; url: string; expiresAt: string } | null>(null);
  const [markFor, setMarkFor] = useState<number | null>(null);
  const [mark, setMark] = useState('');
  const [markComment, setMarkComment] = useState('');
  const [openLogbook, setOpenLogbook] = useState<Logbook | null>(null);

  const isSupervisor = user?.role === 'SUPERVISOR';

  const load = useCallback(async () => {
    try {
      setRows(await internshipApi.mine());
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (isSupervisor) void load();
  }, [isSupervisor, load]);

  function startMark(row: InternshipSummary) {
    setMarkFor(row.placementId);
    setMark(row.internalMark === null ? '' : String(row.internalMark));
    setMarkComment(row.internalComment ?? '');
    setError(null);
    setNotice(null);
  }

  async function handleSaveMark(e: FormEvent, row: InternshipSummary) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await internshipApi.saveMark(row.placementId, Number(mark), markComment.trim());
      setNotice(`Mark saved for ${row.studentName}.`);
      setMarkFor(null);
      await load();
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  async function handleSendLink(row: InternshipSummary) {
    setBusy(true);
    setError(null);
    setNotice(null);
    setShownLink(null);
    try {
      const sent = await internshipApi.sendLinkAsSupervisor(row.placementId);
      setShownLink(sent.link ? { studentName: row.studentName, url: sent.link, expiresAt: sent.expiresAt } : null);
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  async function handleToggleLogbook(row: InternshipSummary) {
    if (openLogbook?.placementId === row.placementId) {
      setOpenLogbook(null);
      return;
    }
    setError(null);
    try {
      setOpenLogbook(await internshipApi.staffLogbook(row.placementId));
    } catch (err) {
      setError(messageOf(err));
    }
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isSupervisor) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">My interns</h1>
        <p className="text-secondary mb-0">This page is for supervisors. Your role is {user.role}.</p>
      </div>
    );
  }

  return (
    <div className="d-flex flex-column gap-3">
      <h1 className="h3 mb-0">My interns</h1>
      <div aria-live="polite">
        {error && <div className="alert alert-danger mb-0" role="alert">{error}</div>}
        {notice && <div className="alert alert-success mb-0">{notice}</div>}
        {shownLink && (
          <div className="alert alert-info mb-0 py-2 small">
            <div className="mb-1">
              Verification link for <strong>{shownLink.studentName}</strong>'s industry supervisor. Give it to them:
              it needs no account and expires on {formatDate(shownLink.expiresAt)}. Showing a new link cancels the old one.
            </div>
            <div className="input-group input-group-sm">
              <input className="form-control" readOnly value={shownLink.url}
                     aria-label="Verification link" onFocus={(e) => e.target.select()} />
              <button type="button" className="btn btn-outline-secondary"
                      onClick={() => void navigator.clipboard?.writeText(shownLink.url)}>
                Copy
              </button>
            </div>
          </div>
        )}
      </div>

      {loading ? (
        <p className="text-secondary">Loading...</p>
      ) : rows.length === 0 ? (
        <div className="tm-card p-4 text-center text-secondary">
          No interns are assigned to you yet. The Chairperson assigns you when a placement is approved.
        </div>
      ) : (
        rows.map((row) => (
          <article key={row.placementId} className="tm-card p-3">
            <div className="d-flex flex-wrap justify-content-between gap-2">
              <div>
                <h2 className="h5 mb-1">{row.studentName}</h2>
                <div className="small text-secondary">
                  Group {row.groupId} &middot; {row.studentNumber} &middot; {row.companyName} &middot; {row.jobRole} &middot;{' '}
                  {formatDate(row.startDate)} to {formatDate(row.endDate)}
                </div>
              </div>
              <div className="d-flex gap-2 align-items-start">
                {row.evaluationReceived
                  ? <span className="badge text-bg-success">Industry evaluation received</span>
                  : <span className="badge text-bg-warning">Industry evaluation pending</span>}
              </div>
            </div>

            <div className="small mt-2">
              Logbook: {row.submittedWeeks} of {row.totalWeeks} weeks written, {row.verifiedWeeks} verified.
            </div>
            {row.flaggedWeeks.length > 0 && (
              <div className="alert alert-danger py-2 small mt-2 mb-0">
                Not verified in time: {row.flaggedWeeks.map((w) => `week ${w}`).join(', ')}.
                You can show a new link for the industry supervisor.
              </div>
            )}

            <div className="small mt-2">
              <div>Your mark: <strong>{formatMark(row.internalMark)}</strong></div>
              <div>Industry mark: <strong>{formatMark(row.industryMark)}</strong></div>
              <div>
                Combined mark: <strong>{formatMark(row.combinedMark)}</strong>{' '}
                <span className="text-secondary">({row.markNote})</span>
              </div>
            </div>

            <div className="d-flex flex-wrap gap-2 mt-3">
              <button type="button" className="btn btn-outline-primary btn-sm" disabled={busy}
                      onClick={() => startMark(row)}>
                {row.internalMark === null ? 'Enter my mark' : 'Change my mark'}
              </button>
              <button type="button" className="btn btn-outline-secondary btn-sm" disabled={busy}
                      onClick={() => void handleSendLink(row)}>
                Show link for industry supervisor
              </button>
              <button type="button" className="btn btn-outline-secondary btn-sm"
                      onClick={() => void handleToggleLogbook(row)}>
                {openLogbook?.placementId === row.placementId ? 'Hide logbook' : 'View logbook'}
              </button>
            </div>

            {markFor === row.placementId && (
              <form className="mt-3" onSubmit={(e) => void handleSaveMark(e, row)}>
                <label htmlFor={`mark-${row.placementId}`} className="form-label small">Your mark (0 to 100)</label>
                <input id={`mark-${row.placementId}`} type="number" min={0} max={100} step="0.01"
                       className="form-control form-control-sm mb-2" style={{ maxWidth: '10rem' }}
                       value={mark} onChange={(e) => setMark(e.target.value)} required />
                <label htmlFor={`mark-comment-${row.placementId}`} className="form-label small">Comment (optional)</label>
                <input id={`mark-comment-${row.placementId}`} className="form-control form-control-sm mb-2" maxLength={1000}
                       value={markComment} onChange={(e) => setMarkComment(e.target.value)} />
                <div className="d-flex gap-2">
                  <button type="submit" className="btn btn-primary btn-sm" disabled={busy || mark === ''}>
                    Save mark
                  </button>
                  <button type="button" className="btn btn-outline-secondary btn-sm" disabled={busy}
                          onClick={() => setMarkFor(null)}>
                    Cancel
                  </button>
                </div>
              </form>
            )}

            {openLogbook?.placementId === row.placementId && (
              <div className="mt-3 d-flex flex-column gap-2">
                {openLogbook.weeks.map((week) => (
                  <div key={week.weekNumber} className="border rounded p-2 small">
                    <div className="d-flex flex-wrap justify-content-between gap-2">
                      <strong>Week {week.weekNumber}</strong>
                      <span className="d-flex gap-2">
                        {week.flagged && <span className="badge text-bg-danger">Not verified in time</span>}
                        <span className={`badge ${WEEK_STATE_CLASS[week.state]}`}>{WEEK_STATE_LABEL[week.state]}</span>
                      </span>
                    </div>
                    {week.tasks !== null && (
                      <div className="mt-1">
                        <div><strong>Tasks:</strong> <span style={{ whiteSpace: 'pre-wrap' }}>{week.tasks}</span></div>
                        <div><strong>Hours:</strong> {week.hours}</div>
                        <div><strong>Learning:</strong> <span style={{ whiteSpace: 'pre-wrap' }}>{week.learning}</span></div>
                      </div>
                    )}
                  </div>
                ))}
              </div>
            )}
          </article>
        ))
      )}
    </div>
  );
}
