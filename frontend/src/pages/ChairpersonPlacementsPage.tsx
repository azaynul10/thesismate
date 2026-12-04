import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError, api } from '../api/client';
import { Placement, PlacementStatus, placementsApi } from '../api/placements';
import { SupervisorRole } from '../api/supervision';
import PlacementDetails from '../components/PlacementDetails';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

interface FacultyOption {
  supervisorId: number;
  fullName: string;
  remainingSlots: number;
}

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

export default function ChairpersonPlacementsPage({ user, authChecked }: Props) {
  const [status, setStatus] = useState<PlacementStatus | ''>('PENDING');
  const [placements, setPlacements] = useState<Placement[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [openId, setOpenId] = useState<number | null>(null);
  const [mode, setMode] = useState<'approve' | 'reject'>('approve');
  const [faculty, setFaculty] = useState<FacultyOption[]>([]);
  const [facultyId, setFacultyId] = useState('');
  const [role, setRole] = useState<SupervisorRole>('SUPERVISOR');
  const [reason, setReason] = useState('');

  const isChair = user?.role === 'CHAIRPERSON';

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setPlacements(await placementsApi.forChairperson(status));
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, [status]);

  useEffect(() => {
    if (isChair) void load();
  }, [isChair, load]);

  async function openDecision(p: Placement, next: 'approve' | 'reject') {
    setOpenId(p.id);
    setMode(next);
    setReason('');
    setFacultyId('');
    setRole('SUPERVISOR');
    if (next === 'approve') {
      const params = new URLSearchParams({ semester: p.semester, track: 'INTERNSHIP', hasSlots: 'true', size: '50' });
      try {
        const page = await api<{ items: FacultyOption[] }>(`/supervisors?${params.toString()}`);
        setFaculty(page.items);
      } catch (e) {
        setError(messageOf(e));
      }
    }
  }

  async function handleDecision(e: FormEvent, p: Placement) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      if (mode === 'approve') {
        await placementsApi.approve(p.id, Number(facultyId), role, reason.trim());
        setNotice(`Placement approved for ${p.studentName}.`);
      } else {
        await placementsApi.reject(p.id, reason.trim());
        setNotice(`Placement rejected for ${p.studentName}.`);
      }
      setOpenId(null);
      await load();
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isChair) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Internship placements</h1>
        <p className="text-secondary mb-0">This page is for the Chairperson. Your role is {user.role}.</p>
      </div>
    );
  }

  return (
    <div className="d-flex flex-column gap-3">
      <div className="d-flex flex-wrap justify-content-between align-items-end gap-2">
        <h1 className="h3 mb-0">Internship placements</h1>
        <div>
          <label htmlFor="pl-filter" className="form-label small mb-1">Status</label>
          <select id="pl-filter" className="form-select form-select-sm" value={status}
                  onChange={(e) => setStatus(e.target.value as PlacementStatus | '')}>
            <option value="PENDING">Pending</option>
            <option value="APPROVED">Approved</option>
            <option value="REJECTED">Rejected</option>
            <option value="WITHDRAWN">Withdrawn</option>
            <option value="">All</option>
          </select>
        </div>
      </div>

      <div aria-live="polite">
        {error && <div className="alert alert-danger mb-0" role="alert">{error}</div>}
        {notice && <div className="alert alert-success mb-0">{notice}</div>}
      </div>

      {loading ? (
        <p className="text-secondary">Loading...</p>
      ) : placements.length === 0 ? (
        <div className="tm-card p-4 text-center text-secondary">No applications.</div>
      ) : (
        placements.map((p) => (
          <article key={p.id} className="tm-card p-4">
            <PlacementDetails p={p} />

            {p.status === 'PENDING' && openId !== p.id && (
              <div className="d-flex gap-2 mt-3">
                <button type="button" className="btn btn-primary btn-sm" onClick={() => void openDecision(p, 'approve')}>
                  Approve
                </button>
                <button type="button" className="btn btn-outline-danger btn-sm"
                        onClick={() => void openDecision(p, 'reject')}>
                  Reject
                </button>
              </div>
            )}

            {openId === p.id && (
              <form className="mt-3 border-top pt-3" onSubmit={(e) => void handleDecision(e, p)}>
                {mode === 'approve' && (
                  <div className="row g-2 mb-2">
                    <div className="col-md-8">
                      <label htmlFor={`pl-fac-${p.id}`} className="form-label small">Internal supervisor</label>
                      <select id={`pl-fac-${p.id}`} className="form-select form-select-sm" value={facultyId}
                              onChange={(e) => setFacultyId(e.target.value)} required>
                        <option value="">Select faculty with free internship slots...</option>
                        {faculty.map((f) => (
                          <option key={f.supervisorId} value={f.supervisorId}>
                            {f.fullName} ({f.remainingSlots} free)
                          </option>
                        ))}
                      </select>
                    </div>
                    <div className="col-md-4">
                      <label htmlFor={`pl-role-${p.id}`} className="form-label small">As</label>
                      <select id={`pl-role-${p.id}`} className="form-select form-select-sm" value={role}
                              onChange={(e) => setRole(e.target.value as SupervisorRole)}>
                        <option value="SUPERVISOR">Supervisor</option>
                        <option value="CO_SUPERVISOR">Co-supervisor</option>
                      </select>
                    </div>
                  </div>
                )}
                <label htmlFor={`pl-reason-${p.id}`} className="form-label small">
                  {mode === 'approve' ? 'Note (optional)' : 'Reason for rejecting (the student will see this)'}
                </label>
                <textarea id={`pl-reason-${p.id}`} className="form-control mb-2" rows={2} maxLength={500}
                          value={reason} onChange={(e) => setReason(e.target.value)} required={mode === 'reject'} />
                <div className="d-flex gap-2">
                  <button type="submit" className={`btn btn-sm ${mode === 'approve' ? 'btn-primary' : 'btn-danger'}`}
                          disabled={busy || (mode === 'approve' ? !facultyId : !reason.trim())}>
                    {mode === 'approve' ? 'Approve and assign' : 'Reject application'}
                  </button>
                  <button type="button" className="btn btn-outline-secondary btn-sm" disabled={busy}
                          onClick={() => setOpenId(null)}>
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
