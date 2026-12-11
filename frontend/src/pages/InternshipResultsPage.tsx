import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { InternshipSummary, Weights, formatDate, internshipApi } from '../api/internship';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

/** Coordinator: sets the weights and sees every internship result. Chairperson: sees the results. */
export default function InternshipResultsPage({ user, authChecked }: Props) {
  const [rows, setRows] = useState<InternshipSummary[]>([]);
  const [weights, setWeights] = useState<Weights | null>(null);
  const [internalWeight, setInternalWeight] = useState('50');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [shownLink, setShownLink] = useState<{ studentName: string; url: string; expiresAt: string } | null>(null);

  const isCoordinator = user?.role === 'COORDINATOR';
  const isChairperson = user?.role === 'CHAIRPERSON';
  const allowed = isCoordinator || isChairperson;

  const load = useCallback(async () => {
    try {
      if (isCoordinator) {
        const [list, w] = await Promise.all([internshipApi.coordinatorList(), internshipApi.weights()]);
        setRows(list);
        setWeights(w);
        setInternalWeight(String(w.internalWeight));
      } else {
        setRows(await internshipApi.chairpersonList());
      }
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, [isCoordinator]);

  useEffect(() => {
    if (allowed) void load();
  }, [allowed, load]);

  const internalNumber = Number(internalWeight);
  const weightsValid = internalWeight !== '' && Number.isInteger(internalNumber)
    && internalNumber >= 0 && internalNumber <= 100;

  async function handleSaveWeights(e: FormEvent) {
    e.preventDefault();
    if (!weightsValid) return;
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await internshipApi.saveWeights(internalNumber, 100 - internalNumber);
      setNotice('Weights saved. Combined marks use them from now on.');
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
      const sent = await internshipApi.sendLinkAsCoordinator(row.placementId);
      setShownLink(sent.link ? { studentName: row.studentName, url: sent.link, expiresAt: sent.expiresAt } : null);
    } catch (err) {
      setError(messageOf(err));
    } finally {
      setBusy(false);
    }
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!allowed) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Internship results</h1>
        <p className="text-secondary mb-0">
          This page is for the coordinator and the Chairperson. Your role is {user.role}.
        </p>
      </div>
    );
  }

  return (
    <div className="d-flex flex-column gap-3">
      <h1 className="h3 mb-0">Internship results</h1>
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

      {isCoordinator && (
        <section className="tm-card p-3">
          <h2 className="h5">Weights for the combined mark</h2>
          <p className="small text-secondary">
            Combined mark = internal supervisor mark x internal weight + industry mark x industry weight.
            The industry mark is the average of the four ratings as a percentage of the maximum.
          </p>
          <form className="d-flex flex-wrap align-items-end gap-3" onSubmit={(e) => void handleSaveWeights(e)}>
            <div>
              <label htmlFor="internal-weight" className="form-label small mb-1">Internal supervisor (%)</label>
              <input id="internal-weight" type="number" min={0} max={100} step={1}
                     className="form-control form-control-sm" style={{ width: '9rem' }}
                     value={internalWeight} onChange={(e) => setInternalWeight(e.target.value)} />
            </div>
            <div>
              <div className="form-label small mb-1">Industry supervisor (%)</div>
              <div className="form-control form-control-sm bg-light" style={{ width: '9rem' }}>
                {weightsValid ? 100 - internalNumber : '-'}
              </div>
            </div>
            <button type="submit" className="btn btn-primary btn-sm" disabled={busy || !weightsValid}>
              Save weights
            </button>
          </form>
          {weights && (
            <p className="small text-secondary mb-0 mt-2">
              Now: {weights.internalWeight}% internal, {weights.industryWeight}% industry
              {weights.updatedByName ? `, set by ${weights.updatedByName}` : ''}.
            </p>
          )}
        </section>
      )}

      {loading ? (
        <p className="text-secondary">Loading...</p>
      ) : rows.length === 0 ? (
        <div className="tm-card p-4 text-center text-secondary">No approved internships yet.</div>
      ) : (
        <div className="tm-card p-0 table-responsive">
          <table className="table table-sm align-middle mb-0">
            <thead>
              <tr>
                <th scope="col">Intern</th>
                <th scope="col">Company</th>
                <th scope="col">Logbook</th>
                <th scope="col">Internal</th>
                <th scope="col">Industry</th>
                <th scope="col">Combined</th>
                {isCoordinator && <th scope="col"><span className="visually-hidden">Actions</span></th>}
              </tr>
            </thead>
            <tbody>
              {rows.map((row) => (
                <tr key={row.placementId}>
                  <td>
                    {row.studentName}
                    <div className="small text-secondary">{row.studentNumber}</div>
                  </td>
                  <td>
                    {row.companyName}
                    <div className="small text-secondary">
                      {formatDate(row.startDate)} to {formatDate(row.endDate)}
                    </div>
                  </td>
                  <td className="small">
                    {row.verifiedWeeks}/{row.totalWeeks} verified
                    {row.flaggedWeeks.length > 0 && (
                      <div className="text-danger">{row.flaggedWeeks.length} flagged</div>
                    )}
                  </td>
                  <td>{row.internalMark === null ? '-' : row.internalMark.toFixed(2)}</td>
                  <td>{row.industryMark === null ? '-' : row.industryMark.toFixed(2)}</td>
                  <td>
                    <strong>{row.combinedMark === null ? '-' : row.combinedMark.toFixed(2)}</strong>
                    <div className="small text-secondary">{row.markNote}</div>
                  </td>
                  {isCoordinator && (
                    <td className="text-end">
                      <button type="button" className="btn btn-outline-secondary btn-sm" disabled={busy}
                              onClick={() => void handleSendLink(row)}>
                        Show link
                      </button>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
