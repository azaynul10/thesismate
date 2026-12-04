import { useCallback, useEffect, useState } from 'react';
import { ApiError } from '../api/client';
import { TRACK_LABELS } from '../api/groups';
import { ROLE_LABELS, SupervisorRole } from '../api/supervision';
import { SupervisionChange, supervisionChangeApi } from '../api/supervisionChange';

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

export default function SupervisorChangeSection() {
  const [items, setItems] = useState<SupervisionChange[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [rejectingId, setRejectingId] = useState<number | null>(null);
  const [reason, setReason] = useState('');

  const load = useCallback(async () => {
    try {
      setItems(await supervisionChangeApi.pendingForSupervisor());
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  async function run(action: () => Promise<unknown>, success: string) {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await action();
      setNotice(success);
      setRejectingId(null);
      setReason('');
      await load();
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setBusy(false);
    }
  }

  if (loading) {
    return null;
  }

  return (
    <div className="tm-card p-4 mb-4">
      <h2 className="h5 mb-1">Supervisor change requests</h2>
      <p className="small text-secondary">
        Groups that want you to replace one of their supervisors. If you agree, the coordinator
        makes the final decision. Nothing is reserved for you until then.
      </p>

      <div aria-live="polite">
        {error && (
          <div className="alert alert-danger" role="alert">
            {error}
          </div>
        )}
        {notice && <div className="alert alert-success">{notice}</div>}
      </div>

      {items.length === 0 ? (
        <p className="text-secondary mb-0">No change requests waiting for you.</p>
      ) : (
        <ul className="list-group list-group-flush">
          {items.map((c) => (
            <li key={c.id} className="list-group-item px-0">
              <div className="d-flex flex-wrap justify-content-between align-items-start gap-2">
                <div>
                  <strong>
                    {TRACK_LABELS[c.track as keyof typeof TRACK_LABELS]} group, {c.semester}
                  </strong>
                  <div className="small text-secondary">
                    Replacing {c.currentSupervisorName} as{' '}
                    {ROLE_LABELS[c.role as SupervisorRole]}
                  </div>
                </div>
                <span className="small text-secondary">
                  Sent {new Date(c.createdAt).toLocaleDateString()}
                </span>
              </div>
              <div className="small mt-2">
                <span className="text-secondary">Members: </span>
                {c.groupMembers.join(', ')}
              </div>
              <p className="small mb-2 mt-2" style={{ whiteSpace: 'pre-wrap' }}>
                {c.reason}
              </p>

              {rejectingId === c.id ? (
                <div>
                  <label htmlFor={`rej-${c.id}`} className="form-label small">
                    Reason for declining
                  </label>
                  <textarea
                    id={`rej-${c.id}`}
                    className="form-control mb-2"
                    rows={2}
                    value={reason}
                    onChange={(e) => setReason(e.target.value)}
                  />
                  <button
                    type="button"
                    className="btn btn-danger btn-sm me-2"
                    disabled={busy || reason.trim() === ''}
                    onClick={() =>
                      void run(
                        () => supervisionChangeApi.supervisorReject(c.id, reason.trim()),
                        'Request declined.',
                      )
                    }
                  >
                    Confirm decline
                  </button>
                  <button
                    type="button"
                    className="btn btn-outline-secondary btn-sm"
                    disabled={busy}
                    onClick={() => {
                      setRejectingId(null);
                      setReason('');
                    }}
                  >
                    Cancel
                  </button>
                </div>
              ) : (
                <div>
                  <button
                    type="button"
                    className="btn btn-success btn-sm me-2"
                    disabled={busy}
                    onClick={() =>
                      void run(
                        () => supervisionChangeApi.supervisorAccept(c.id),
                        'You agreed. The request now goes to the coordinator.',
                      )
                    }
                  >
                    Agree
                  </button>
                  <button
                    type="button"
                    className="btn btn-outline-danger btn-sm"
                    disabled={busy}
                    onClick={() => setRejectingId(c.id)}
                  >
                    Decline
                  </button>
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}