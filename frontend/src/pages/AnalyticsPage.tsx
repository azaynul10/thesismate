import { ReactNode, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { Analytics, analyticsApi } from '../api/analytics';
import { ApiError } from '../api/client';
import { TRACK_LABELS } from '../api/groups';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

const messageOf = (e: unknown) => (e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
const day = (value: string) => new Date(`${value}T00:00:00`).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });

function Tile({ label, value }: { label: string; value: string | number }) {
  return (
    <div className="col-6 col-md">
      <div className="tm-card p-3 h-100">
        <div className="small text-secondary">{label}</div>
        <div className="h3 mb-0">{value}</div>
      </div>
    </div>
  );
}

/** A percentage as text with a thin bar beside it. The bar only repeats the text, so screen readers skip it. */
function Meter({ percent }: { percent: number | null }) {
  if (percent === null) return <span className="text-secondary">n/a</span>;
  return (
    <div className="d-flex align-items-center gap-2">
      <span style={{ minWidth: '3rem' }}>{percent}%</span>
      <div aria-hidden="true" className="flex-grow-1 rounded" style={{ height: 6, minWidth: 60, background: '#dbeafe' }}>
        <div className="rounded" style={{ height: 6, width: `${Math.min(percent, 100)}%`, background: 'var(--tm-accent)' }} />
      </div>
    </div>
  );
}

function Section({ title, note, headers, empty, children }: {
  title: string;
  note?: string;
  headers: string[];
  empty: string | null;
  children: ReactNode;
}) {
  return (
    <section className="tm-card p-3 mb-3" aria-label={title}>
      <h2 className="h5 mb-1">{title}</h2>
      {note && <p className="small text-secondary mb-2">{note}</p>}
      {empty ? (
        <p className="text-secondary mb-0">{empty}</p>
      ) : (
        <div className="table-responsive">
          <table className="table table-sm align-middle mb-0">
            <thead>
              <tr>{headers.map((h) => <th key={h} scope="col">{h}</th>)}</tr>
            </thead>
            <tbody>{children}</tbody>
          </table>
        </div>
      )}
    </section>
  );
}

export default function AnalyticsPage({ user, authChecked }: Props) {
  const isCoordinator = user?.role === 'COORDINATOR';
  const [semesters, setSemesters] = useState<string[] | null>(null);
  const [semester, setSemester] = useState('');
  const [data, setData] = useState<Analytics | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!isCoordinator) return;
    analyticsApi
      .semesters()
      .then((list) => {
        setSemesters(list);
        setSemester(list[0] ?? '');
      })
      .catch((e: unknown) => setError(messageOf(e)));
  }, [isCoordinator]);

  useEffect(() => {
    if (!semester) return undefined;
    let cancelled = false; // a slow answer for the previous semester must not replace the new one
    setError(null);
    analyticsApi
      .get(semester)
      .then((d) => !cancelled && setData(d))
      .catch((e: unknown) => !cancelled && setError(messageOf(e)));
    return () => {
      cancelled = true;
    };
  }, [semester]);

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isCoordinator) return <p>Only the coordinator can see the analytics.</p>;

  const current = data?.semester === semester ? data : null;
  return (
    <div>
      <div className="d-flex flex-wrap justify-content-between align-items-end gap-3 mb-3">
        <h1 className="h3 mb-0">Coordination analytics</h1>
        {semesters && semesters.length > 0 && (
          <div className="d-flex align-items-end gap-2">
            <div>
              <label htmlFor="an-semester" className="form-label small mb-1">Semester</label>
              <select id="an-semester" className="form-select" value={semester} onChange={(e) => setSemester(e.target.value)}>
                {semesters.map((s) => <option key={s} value={s}>{s}</option>)}
              </select>
            </div>
            <a className="btn btn-primary" href={analyticsApi.pdfUrl(semester)} download>Download PDF</a>
          </div>
        )}
      </div>
      {error && <div className="alert alert-danger" role="alert">{error}</div>}
      {semesters?.length === 0 && <p className="text-secondary">There are no groups or supervisor capacities yet.</p>}
      {!current && !error && semesters?.length !== 0 && <p className="text-secondary">Loading...</p>}

      {current && (
        <>
          <div className="row g-2 mb-3">
            <Tile label="Active groups" value={current.totals.activeGroups} />
            <Tile label="Students" value={current.totals.students} />
            <Tile label="Without supervisor" value={current.totals.unmatchedGroups} />
            <Tile label="Overdue milestones" value={current.totals.overdueMilestones} />
            <Tile label="Average completion" value={current.totals.averageCompletion === null ? 'n/a' : `${current.totals.averageCompletion}%`} />
          </div>

          <Section title="Supervisor workload" headers={['Supervisor', 'Used slots', 'Load', 'Completed groups']}
            empty={current.workload.length === 0 ? 'No supervisor has set a capacity for this semester.' : null}>
            {current.workload.map((w) => (
              <tr key={w.supervisorId}>
                <td>{w.supervisorName}</td>
                <td>
                  {w.usedSlots} of {w.capacity}
                  {w.capacity > 0 && w.usedSlots >= w.capacity && <span className="badge text-bg-light border text-dark ms-2">Full</span>}
                </td>
                <td style={{ minWidth: 160 }}><Meter percent={w.usedPercent} /></td>
                <td>{w.completedGroups}</td>
              </tr>
            ))}
          </Section>

          <Section title="Groups without a supervisor" headers={['Group', 'Track', 'Members', 'Created', 'Open requests']}
            empty={current.unmatched.length === 0 ? 'Every active group has a supervisor.' : null}>
            {current.unmatched.map((g) => (
              <tr key={g.groupId}>
                <td>{g.groupId}</td>
                <td>{TRACK_LABELS[g.track]}</td>
                <td>{g.memberNames.join(', ')}</td>
                <td>{day(g.createdOn)}</td>
                <td>{g.openRequests}</td>
              </tr>
            ))}
          </Section>

          <Section title="Approval rates" note="Approved out of all decisions. Waiting items are not part of the rate."
            headers={['Decision', 'Approved', 'Declined', 'Waiting', 'Rate']} empty={null}>
            {current.approvals.map((a) => (
              <tr key={a.label}>
                <td>{a.label}</td>
                <td>{a.approved}</td>
                <td>{a.declined}</td>
                <td>{a.waiting}</td>
                <td style={{ minWidth: 160 }}><Meter percent={a.ratePercent} /></td>
              </tr>
            ))}
          </Section>

          <Section title="Progress per track"
            headers={['Track', 'Groups', 'Supervised', 'Average completion', 'Overdue milestones', 'Overdue tasks', 'Passed Pre-Thesis 1', 'Passed Pre-Thesis 2', 'Passed final']}
            empty={null}>
            {current.tracks.map((t) => (
              <tr key={t.track}>
                <td>{TRACK_LABELS[t.track]}</td>
                <td>{t.groups}</td>
                <td>{t.matchedGroups}</td>
                <td style={{ minWidth: 150 }}><Meter percent={t.averageCompletion} /></td>
                <td>{t.overdueMilestones}</td>
                <td>{t.overdueTasks}</td>
                <td>{t.passedPreThesis1}</td>
                <td>{t.passedPreThesis2}</td>
                <td>{t.passedFinal}</td>
              </tr>
            ))}
          </Section>

          <Section title="Overdue milestones" headers={['Group', 'Track', 'Milestone', 'Due', 'Days late']}
            empty={current.overdue.length === 0 ? 'No milestone is overdue.' : null}>
            {current.overdue.map((o, i) => (
              <tr key={i}>
                <td>{o.groupId}</td>
                <td>{TRACK_LABELS[o.track]}</td>
                <td>{o.milestone}</td>
                <td>{day(o.dueDate)}</td>
                <td>{o.daysOverdue}</td>
              </tr>
            ))}
          </Section>
          <p className="small text-secondary">Calculated from live records on {new Date(current.generatedAt).toLocaleString()}.</p>
        </>
      )}
    </div>
  );
}
