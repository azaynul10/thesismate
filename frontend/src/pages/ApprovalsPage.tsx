import { FormEvent, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApprovalItem, approvalsApi, Decision } from '../api/approvals';
import { ApiError } from '../api/client';
import { Report, ReportStatus, reportsApi } from '../api/reports';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

// F13: supervisors decide on SUBMITTED reports, the coordinator or chairperson on SUPERVISOR_APPROVED reports.
// Every decision needs a reason and is shown in the decision log. Anyone with access can look up a group's reports.
export default function ApprovalsPage({ user, authChecked }: Props) {
  const [queue, setQueue] = useState<ApprovalItem[]>([]);
  const [reasons, setReasons] = useState<Record<number, string>>({});
  const [logs, setLogs] = useState<Record<number, Decision[]>>({});
  const [groupId, setGroupId] = useState('');
  const [reports, setReports] = useState<Report[]>([]);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');

  const role = user?.role;
  const isStaff = role === 'SUPERVISOR' || role === 'COORDINATOR' || role === 'CHAIRPERSON';
  const approveTo: ReportStatus = role === 'SUPERVISOR' ? 'SUPERVISOR_APPROVED' : 'COMMITTEE_APPROVED';

  function fail(e: unknown) {
    setMessage('');
    setError(e instanceof ApiError ? e.message : 'Something went wrong');
  }

  async function loadQueue() {
    try {
      setQueue(await approvalsApi.queue());
    } catch (err) {
      fail(err);
    }
  }

  useEffect(() => {
    if (authChecked && isStaff) {
      void loadQueue();
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [authChecked, isStaff]);

  if (!authChecked) return null;
  if (!user) return <Navigate to="/login" replace />;

  async function decide(item: ApprovalItem, decision: ReportStatus) {
    setError('');
    setMessage('');
    try {
      await approvalsApi.decide(item.reportId, decision, reasons[item.reportId] ?? '', item.latestVersionId);
      setMessage(`Decision saved: ${decision.replace(/_/g, ' ')}.`);
      setReasons((old) => ({ ...old, [item.reportId]: '' }));
      await loadQueue();
      if (logs[item.reportId]) await showLog(item.reportId);
    } catch (err) {
      fail(err);
    }
  }

  async function showLog(reportId: number) {
    setError('');
    try {
      const entries = await approvalsApi.log(reportId);
      setLogs((old) => ({ ...old, [reportId]: entries }));
    } catch (err) {
      fail(err);
    }
  }

  async function loadReports(e: FormEvent) {
    e.preventDefault();
    setError('');
    setMessage('');
    try {
      setReports(await reportsApi.list(Number(groupId)));
    } catch (err) {
      setReports([]);
      fail(err);
    }
  }

  function renderLog(reportId: number) {
    const entries = logs[reportId];
    if (!entries) return null;
    if (entries.length === 0) return <p className="small text-secondary mt-2 mb-0">No decisions yet.</p>;
    return (
      <ul className="list-group list-group-flush mt-2">
        {entries.map((d) => (
          <li key={d.id} className="list-group-item px-0">
            <strong>{d.fromStatus.replace(/_/g, ' ')}</strong> &rarr; <strong>{d.toStatus.replace(/_/g, ' ')}</strong>
            {' '}by {d.decidedByName}{' '}
            <span className="small text-secondary">{new Date(d.decidedAt).toLocaleString()}</span>
            <br />
            <span>Reason: {d.reason}</span>
          </li>
        ))}
      </ul>
    );
  }

  return (
    <>
      <h1 className="h3 mb-3">Report approvals</h1>
      {error && <div className="alert alert-danger" role="alert">{error}</div>}
      {message && <div className="alert alert-success" role="status">{message}</div>}

      {isStaff && (
        <section aria-label="Approval queue" className="mb-4">
          <h2 className="h5 mb-3">
            {role === 'SUPERVISOR' ? 'Reports waiting for your decision' : 'Reports waiting for the committee'}
          </h2>
          {queue.length === 0 && <p className="text-secondary">Nothing is waiting.</p>}
          {queue.map((item) => (
            <div key={item.reportId} className="card mb-3">
              <div className="card-header d-flex justify-content-between">
                <span>
                  Group {item.groupId} &middot; {item.track} &middot; {item.semester} &middot;{' '}
                  {item.phase.replace(/_/g, ' ')}
                </span>
                <span className="badge text-bg-light border text-dark">{item.status.replace(/_/g, ' ')}</span>
              </div>
              <div className="card-body">
                <p className="small text-secondary">
                  Latest version: {item.latestVersionNo ?? 'none'}
                  {item.latestVersionId && (
                    <>
                      {' '}
                      &middot;{' '}
                      <a href={reportsApi.fileUrl(item.latestVersionId, 'REPORT')}>Download report</a>
                    </>
                  )}
                </p>
                <textarea
                  className="form-control mb-2"
                  rows={2}
                  maxLength={1000}
                  placeholder="Reason (required)"
                  value={reasons[item.reportId] ?? ''}
                  onChange={(e) => setReasons({ ...reasons, [item.reportId]: e.target.value })}
                />
                <div className="d-flex flex-wrap gap-2">
                  <button type="button" className="btn btn-success btn-sm" onClick={() => decide(item, approveTo)}>
                    Approve
                  </button>
                  <button
                    type="button"
                    className="btn btn-warning btn-sm"
                    onClick={() => decide(item, 'REVISION_REQUIRED')}
                  >
                    Require revision
                  </button>
                  <button type="button" className="btn btn-danger btn-sm" onClick={() => decide(item, 'REJECTED')}>
                    Reject
                  </button>
                  <button
                    type="button"
                    className="btn btn-outline-secondary btn-sm"
                    onClick={() => showLog(item.reportId)}
                  >
                    Decision log
                  </button>
                </div>
                {renderLog(item.reportId)}
              </div>
            </div>
          ))}
        </section>
      )}

      <section aria-label="Look up a group">
        <h2 className="h5 mb-3">Status and decision log of a group</h2>
        <form className="row g-2 mb-3" onSubmit={loadReports}>
          <div className="col-auto">
            <label htmlFor="approvalGroupId" className="visually-hidden">Group id</label>
            <input
              id="approvalGroupId"
              className="form-control"
              type="number"
              min={1}
              placeholder="Group id"
              value={groupId}
              onChange={(e) => setGroupId(e.target.value)}
              required
            />
          </div>
          <div className="col-auto">
            <button className="btn btn-primary" type="submit">Load reports</button>
          </div>
        </form>
        {reports.map((r) => (
          <div key={r.id} className="card mb-3">
            <div className="card-header d-flex justify-content-between">
              <span>{r.phase.replace(/_/g, ' ')}</span>
              <span className="badge text-bg-light border text-dark">{r.status.replace(/_/g, ' ')}</span>
            </div>
            <div className="card-body">
              <button type="button" className="btn btn-outline-secondary btn-sm" onClick={() => showLog(r.id)}>
                Decision log
              </button>
              {renderLog(r.id)}
            </div>
          </div>
        ))}
      </section>
    </>
  );
}
