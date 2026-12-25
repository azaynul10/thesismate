import { useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { Demo, DemoCase, acceptanceApi } from '../api/acceptance';
import { ApiError } from '../api/client';
import DemoSummary, { CaseText, ResultBadge } from '../components/DemoSummary';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

const messageOf = (e: unknown) => (e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');

function CaseRow({ c, canMark, busy, onMark }: {
  c: DemoCase;
  canMark: boolean;
  busy: boolean;
  onMark: (passed: boolean, notes: string) => void;
}) {
  const [notes, setNotes] = useState(c.notes ?? '');
  const id = `notes-${c.testCaseId}`;
  return (
    <li className="border-top py-3">
      <div className="d-flex flex-wrap justify-content-between gap-2">
        <strong>{c.title}</strong>
        <ResultBadge passed={c.passed} />
      </div>
      <div className="small text-secondary">R{c.requirementNumber}. {c.requirementTitle}</div>
      <CaseText c={c} />
      {canMark ? (
        <div className="mt-2">
          <label htmlFor={id} className="form-label small mb-1">Notes (needed for Fail)</label>
          <textarea id={id} className="form-control mb-2" rows={2} maxLength={2000} value={notes} onChange={(e) => setNotes(e.target.value)} />
          <button type="button" className="btn btn-outline-success btn-sm me-2" disabled={busy} onClick={() => onMark(true, notes)}>Pass</button>
          <button type="button" className="btn btn-outline-danger btn-sm" disabled={busy || !notes.trim()} onClick={() => onMark(false, notes)}>Fail</button>
        </div>
      ) : (
        c.notes && <div className="small mt-1" style={{ whiteSpace: 'pre-wrap' }}><strong>Notes:</strong> {c.notes}</div>
      )}
    </li>
  );
}

export default function DemosPage({ user, authChecked }: Props) {
  const isFaculty = user !== null && user.role !== 'STUDENT';
  const [demos, setDemos] = useState<Demo[] | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      setDemos(await acceptanceApi.myDemos());
    } catch (e) {
      setError(messageOf(e));
    }
  }, []);

  useEffect(() => {
    if (isFaculty) void load();
  }, [isFaculty, load]);

  async function run(action: () => Promise<unknown>, success: string | null) {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await action();
      setNotice(success);
      await load();
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setBusy(false);
    }
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isFaculty) return <Navigate to="/acceptance-tests" replace />;

  function card(d: Demo) {
    const open = d.totalCases - d.markedCases;
    return (
      <article key={d.id} className="tm-card p-3 mb-3">
        <DemoSummary demo={d} />
        <div className="text-secondary mt-1">Project group {d.groupId}: {d.memberNames.join(', ')}</div>
        {d.status === 'SCHEDULED' && !d.canMark && (
          <p className="small text-secondary mt-2 mb-0">Marking opens when the demo starts.</p>
        )}
        <details open={d.canMark} className="mt-2">
          <summary>Test cases ({d.markedCases} of {d.totalCases} marked)</summary>
          <ul className="list-unstyled mb-0 mt-2">
            {d.cases.map((c) => (
              <CaseRow key={c.testCaseId} c={c} canMark={d.canMark} busy={busy}
                onMark={(passed, notes) => void run(() => acceptanceApi.mark(d.id, c.testCaseId, passed, notes), null)} />
            ))}
          </ul>
        </details>
        {d.canMark && (
          <button type="button" className="btn btn-primary mt-2 me-2" disabled={busy || open > 0}
            onClick={() => {
              if (window.confirm('Complete the demo? The results cannot be changed afterwards.')) {
                void run(() => acceptanceApi.completeDemo(d.id), 'Demo completed. Failed cases are now tasks of the group.');
              }
            }}>
            {open > 0 ? `Mark ${open} more to complete` : 'Complete demo'}
          </button>
        )}
        {d.canCancel && (
          <button type="button" className="btn btn-outline-danger mt-2" disabled={busy}
            onClick={() => {
              if (window.confirm('Cancel this demo?')) void run(() => acceptanceApi.cancelDemo(d.id), 'Demo cancelled.');
            }}>Cancel demo</button>
        )}
      </article>
    );
  }

  const upcoming = (demos ?? []).filter((d) => d.status === 'SCHEDULED');
  const past = (demos ?? []).filter((d) => d.status === 'COMPLETED');
  return (
    <div>
      <h1 className="h3 mb-3">Project demos</h1>
      <div aria-live="polite">
        {error && <div className="alert alert-danger" role="alert">{error}</div>}
        {notice && <div className="alert alert-success" role="status">{notice}</div>}
      </div>
      {!demos && !error && <p className="text-secondary">Loading...</p>}
      {demos && (
        <>
          <h2 className="h5">Scheduled</h2>
          {upcoming.length === 0 && <p className="text-secondary">No scheduled demos.</p>}
          {upcoming.map(card)}
          <h2 className="h5 mt-4">Completed</h2>
          {past.length === 0 && <p className="text-secondary">No completed demos.</p>}
          {past.map(card)}
        </>
      )}
    </div>
  );
}
