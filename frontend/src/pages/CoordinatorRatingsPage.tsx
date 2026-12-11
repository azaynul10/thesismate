import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { ModerationRow, ratingsApi, stars } from '../api/ratings';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

export default function CoordinatorRatingsPage({ user, authChecked }: Props) {
  const [rows, setRows] = useState<ModerationRow[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [hidingId, setHidingId] = useState<number | null>(null);
  const [reason, setReason] = useState('');

  const isCoordinator = user?.role === 'COORDINATOR';

  const load = useCallback(async () => {
    try {
      setRows(await ratingsApi.all());
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (isCoordinator) void load();
  }, [isCoordinator, load]);

  async function handleHide(e: FormEvent, row: ModerationRow) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await ratingsApi.hide(row.id, reason.trim());
      setNotice('Feedback hidden. It no longer counts in the average.');
      setHidingId(null);
      await load();
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isCoordinator) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Supervisor feedback moderation</h1>
        <p className="text-secondary mb-0">This page is for the coordinator. Your role is {user.role}.</p>
      </div>
    );
  }

  return (
    <div className="d-flex flex-column gap-3">
      <h1 className="h3 mb-0">Supervisor feedback moderation</h1>
      <div aria-live="polite">
        {error && <div className="alert alert-danger mb-0" role="alert">{error}</div>}
        {notice && <div className="alert alert-success mb-0">{notice}</div>}
      </div>
      {loading ? (
        <p className="text-secondary">Loading...</p>
      ) : rows.length === 0 ? (
        <div className="tm-card p-4 text-center text-secondary">No ratings yet.</div>
      ) : (
        rows.map((r) => (
          <article key={r.id} className={`tm-card p-3 ${r.hidden ? 'opacity-75' : ''}`}>
            <div className="d-flex flex-wrap justify-content-between gap-2">
              <div>
                <strong>{r.supervisorName}</strong>{' '}
                <span className="text-warning" aria-label={`${r.score} out of 5`}>{stars(r.score)}</span>
                <div className="small text-secondary">
                  by {r.studentName} &middot; {new Date(r.createdAt).toLocaleString()}
                </div>
              </div>
              {r.hidden && <span className="badge text-bg-secondary align-self-start">Hidden</span>}
            </div>
            {r.comment && <p className="small mb-1 mt-2" style={{ whiteSpace: 'pre-wrap' }}>{r.comment}</p>}
            {r.hidden && (
              <div className="small text-secondary">
                Hidden by {r.hiddenByName}: {r.hiddenReason}
              </div>
            )}
            {!r.hidden && hidingId !== r.id && (
              <button type="button" className="btn btn-outline-danger btn-sm mt-2"
                      onClick={() => { setHidingId(r.id); setReason(''); }}>
                Hide
              </button>
            )}
            {hidingId === r.id && (
              <form className="mt-2" onSubmit={(e) => void handleHide(e, r)}>
                <label htmlFor={`hide-reason-${r.id}`} className="form-label small">Reason for hiding</label>
                <input id={`hide-reason-${r.id}`} className="form-control form-control-sm mb-2" maxLength={500}
                       value={reason} onChange={(e) => setReason(e.target.value)} required />
                <div className="d-flex gap-2">
                  <button type="submit" className="btn btn-danger btn-sm" disabled={busy || !reason.trim()}>
                    Hide feedback
                  </button>
                  <button type="button" className="btn btn-outline-secondary btn-sm" disabled={busy}
                          onClick={() => setHidingId(null)}>
                    Cancel
                  </button>
                </div>
              </form>
            )}
          </article>
        ))
      )}
    </div>
  );
}
