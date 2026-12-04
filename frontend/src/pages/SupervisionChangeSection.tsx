import { FormEvent, useCallback, useEffect, useState } from 'react';
import { ApiError } from '../api/client';
import { Group } from '../api/groups';
import { Allocation, ROLE_LABELS, SupervisorOption } from '../api/supervision';
import { ChangeStatus, SupervisionChange, supervisionChangeApi } from '../api/supervisionChange';

interface Props {
  group: Group;
  allocations: Allocation[];
  supervisors: SupervisorOption[];
  isLeader: boolean;
  onChanged: () => void;
}

const STATUS_LABEL: Record<ChangeStatus, string> = {
  PENDING_SUPERVISOR: 'Waiting for the new supervisor',
  PENDING_COORDINATOR: 'Waiting for the coordinator',
  APPROVED: 'Approved',
  REJECTED_BY_SUPERVISOR: 'Declined by the new supervisor',
  REJECTED_BY_COORDINATOR: 'Rejected by the coordinator',
  WITHDRAWN: 'Withdrawn',
};

const STATUS_CLASS: Record<ChangeStatus, string> = {
  PENDING_SUPERVISOR: 'text-bg-warning',
  PENDING_COORDINATOR: 'text-bg-info',
  APPROVED: 'text-bg-success',
  REJECTED_BY_SUPERVISOR: 'text-bg-danger',
  REJECTED_BY_COORDINATOR: 'text-bg-danger',
  WITHDRAWN: 'text-bg-secondary',
};

function isOpen(status: ChangeStatus): boolean {
  return status === 'PENDING_SUPERVISOR' || status === 'PENDING_COORDINATOR';
}

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

export default function SupervisionChangeSection({
  group,
  allocations,
  supervisors,
  isLeader,
  onChanged,
}: Props) {
  const [changes, setChanges] = useState<SupervisionChange[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [allocationId, setAllocationId] = useState('');
  const [newSupervisorId, setNewSupervisorId] = useState('');
  const [reason, setReason] = useState('');

  const load = useCallback(async () => {
    try {
      setChanges(await supervisionChangeApi.forGroup(group.id));
    } catch (e) {
      setError(messageOf(e));
    }
  }, [group.id]);

  useEffect(() => {
    void load();
  }, [load]);

  const assignedIds = new Set(allocations.map((a) => a.supervisorId));
  const candidates = supervisors.filter((s) => !assignedIds.has(s.supervisorId));
  const openAllocationIds = new Set(changes.filter((c) => isOpen(c.status)).map((c) => c.allocationId));
  const changeable = allocations.filter((a) => !openAllocationIds.has(a.id));

  async function run(action: () => Promise<unknown>, success: string): Promise<boolean> {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await action();
      setNotice(success);
      await load();
      onChanged();
      return true;
    } catch (e) {
      setError(messageOf(e));
      return false;
    } finally {
      setBusy(false);
    }
  }

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    const ok = await run(
      () =>
        supervisionChangeApi.create(
          group.id,
          Number(allocationId),
          Number(newSupervisorId),
          reason.trim(),
        ),
      'Change request sent to the new supervisor.',
    );
    if (ok) {
      setAllocationId('');
      setNewSupervisorId('');
      setReason('');
    }
  }

  if (allocations.length === 0 && changes.length === 0) {
    return null;
  }

  return (
    <div className="tm-card p-4 mb-4">
      <h2 className="h5 mb-1">Change a supervisor</h2>
      <p className="small text-secondary">
        Pick the supervisor you want to replace and the one you want instead. The new supervisor
        answers first. If they agree, the coordinator decides. Until then your current supervisor
        stays.
      </p>

      <div aria-live="polite">
        {error && (
          <div className="alert alert-danger" role="alert">
            {error}
          </div>
        )}
        {notice && <div className="alert alert-success">{notice}</div>}
      </div>

      {isLeader && changeable.length > 0 && (
        candidates.length === 0 ? (
          <p className="text-secondary">No other supervisors with free slots right now.</p>
        ) : (
          <form onSubmit={handleSubmit} className="row g-3 mb-3">
            <div className="col-md-6">
              <label htmlFor="chg-allocation" className="form-label">Replace</label>
              <select
                id="chg-allocation"
                className="form-select"
                value={allocationId}
                onChange={(e) => setAllocationId(e.target.value)}
                required
              >
                <option value="">Choose a current supervisor</option>
                {changeable.map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.supervisorName} ({ROLE_LABELS[a.role]})
                  </option>
                ))}
              </select>
            </div>
            <div className="col-md-6">
              <label htmlFor="chg-new" className="form-label">With</label>
              <select
                id="chg-new"
                className="form-select"
                value={newSupervisorId}
                onChange={(e) => setNewSupervisorId(e.target.value)}
                required
              >
                <option value="">Choose a new supervisor</option>
                {candidates.map((s) => (
                  <option key={s.supervisorId} value={s.supervisorId}>
                    {s.fullName} ({s.remainingSlots} {s.remainingSlots === 1 ? 'slot' : 'slots'} open)
                  </option>
                ))}
              </select>
            </div>
            <div className="col-12">
              <label htmlFor="chg-reason" className="form-label">Reason</label>
              <textarea
                id="chg-reason"
                className="form-control"
                rows={3}
                maxLength={1000}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                placeholder="Explain why the group wants this change."
                required
              />
            </div>
            <div className="col-12">
              <button type="submit" className="btn btn-primary" disabled={busy}>
                Request change
              </button>
            </div>
          </form>
        )
      )}
      {!isLeader && allocations.length > 0 && (
        <p className="small text-secondary">
          Only the group leader ({group.leaderName}) can request a supervisor change.
        </p>
      )}

      {changes.length > 0 && (
        <ul className="list-group list-group-flush">
          {changes.map((c) => (
            <li key={c.id} className="list-group-item px-0">
              <div className="d-flex flex-wrap justify-content-between align-items-start gap-2">
                <div>
                  <strong>{c.currentSupervisorName}</strong> to <strong>{c.newSupervisorName}</strong>{' '}
                  <span className="text-secondary small">as {ROLE_LABELS[c.role as keyof typeof ROLE_LABELS]}</span>
                </div>
                <span className={`badge ${STATUS_CLASS[c.status]}`}>{STATUS_LABEL[c.status]}</span>
              </div>
              <p className="small mb-1 mt-2" style={{ whiteSpace: 'pre-wrap' }}>
                {c.reason}
              </p>
              <div className="small text-secondary">
                Sent {new Date(c.createdAt).toLocaleDateString()}
              </div>
              {c.status === 'REJECTED_BY_SUPERVISOR' && c.supervisorResponseReason && (
                <div className="small mt-1">
                  <span className="text-secondary">Reason: </span>
                  {c.supervisorResponseReason}
                </div>
              )}
              {c.status === 'REJECTED_BY_COORDINATOR' && c.coordinatorDecisionReason && (
                <div className="small mt-1">
                  <span className="text-secondary">Reason: </span>
                  {c.coordinatorDecisionReason}
                </div>
              )}
              {isLeader && isOpen(c.status) && (
                <button
                  type="button"
                  className="btn btn-outline-secondary btn-sm mt-2"
                  disabled={busy}
                  onClick={() => void run(() => supervisionChangeApi.withdraw(c.id), 'Change request withdrawn.')}
                >
                  Withdraw
                </button>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}