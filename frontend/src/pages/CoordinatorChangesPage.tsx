import { useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { TRACK_LABELS } from '../api/groups';
import { ROLE_LABELS, SupervisorRole } from '../api/supervision';
import { SupervisionChange, supervisionChangeApi } from '../api/supervisionChange';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

export default function CoordinatorChangesPage({ user, authChecked }: Props) {
  const [items, setItems] = useState<SupervisionChange[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [rejectingId, setRejectingId] = useState<number | null>(null);
  const [reason, setReason] = useState('');

  const isCoordinator = user?.role === 'COORDINATOR';

  const load = useCallback(async () => {
    try {
      setItems(await supervisionChangeApi.pendingForCoordinator());
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (isCoordinator) {
      void load();
    }
  }, [isCoordinator, load]);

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
      // A failed approval (for example a full supervisor) leaves everything unchanged.
      setError(messageOf(e));
      await load();
    } finally {
      setBusy(false);
    }
  }

  if (!authChecked) {
    return <p className="text-secondary">Loading...</p>;
  }
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  if (!isCoordinator) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Supervisor changes</h1>
        <p className="text-secondary mb-0">This page is for coordinators. Your role is {user.role}.</p>
      </div>
    );
  }
  if (loading) {
    return <p className="text-secondary">Loading...</p>;
  }

  return (
    <div>
      <h1 className="h3 mb-1">Supervisor changes</h1>
      <p className="text-secondary mb-3">
        Requests where the new supervisor has already agreed. Approving moves the group to the new
        supervisor in one step. If the new supervisor has no free slot left, the approval fails and
        the current supervisor stays.
      </p>

      <div aria-live="polite">
        {error && (
          <div className="alert alert-danger" role="alert">
            {error}
          </div>
        )}
        {notice && <div className="alert alert-success">{notice}</div>}
      </div>

      <div className="tm-card p-4">
        {items.length === 0 ? (
          <p className="text-secondary mb-0">No requests waiting for a decision.</p>
        ) : (
          <ul className="list-group list-group-flush">
            {items.map((c) => (
              <li key={c.id} className="list-group-item px-0">
                <div className="d-flex flex-wrap justify-content-between align-items-start gap-2">
                  <div>
                    <strong>
                      {TRACK_LABELS[c.track as keyof typeof TRACK_LABELS]} group, {c.semester}
                    </strong>
                    <div>
                      {c.currentSupervisorName} to <strong>{c.newSupervisorName}</strong>{' '}
                      <span className="text-secondary small">
                        as {ROLE_LABELS[c.role as SupervisorRole]}
                      </span>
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
                    <label htmlFor={`crej-${c.id}`} className="form-label small">
                      Reason for rejecting
                    </label>
                    <textarea
                      id={`crej-${c.id}`}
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
                          () => supervisionChangeApi.coordinatorReject(c.id, reason.trim()),
                          'Request rejected. The group keeps its current supervisor.',
                        )
                      }
                    >
                      Confirm rejection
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
                          () => supervisionChangeApi.approve(c.id),
                          'Approved. The group now has the new supervisor.',
                        )
                      }
                    >
                      Approve
                    </button>
                    <button
                      type="button"
                      className="btn btn-outline-danger btn-sm"
                      disabled={busy}
                      onClick={() => setRejectingId(c.id)}
                    >
                      Reject
                    </button>
                  </div>
                )}
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  );
}