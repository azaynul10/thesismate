import { useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { TRACK_LABELS } from '../api/groups';
import { GroupResult, LOW_AVERAGE, StudentResult, formatScore, peerEvaluationApi } from '../api/peerEvaluation';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

function ResultRows({ students, required }: { students: StudentResult[]; required: number }) {
  return (
    <>
      {students.map((s) => (
        <tr key={s.userId} className={s.flagged ? 'table-danger' : undefined}>
          <td>
            {s.fullName}
            {s.studentId && <div className="small text-secondary">{s.studentId}</div>}
          </td>
          {s.hidden ? (
            <td colSpan={6} className="text-secondary small">
              Not shown yet: {s.raters} of {required} teammate{required === 1 ? '' : 's'} have rated.
            </td>
          ) : (
            <>
              <td><strong>{formatScore(s.average)}</strong></td>
              <td>{formatScore(s.contribution)}</td>
              <td>{formatScore(s.reliability)}</td>
              <td>{formatScore(s.communication)}</td>
              <td>{formatScore(s.quality)}</td>
              <td>
                {s.flagged
                  ? <span className="badge text-bg-danger">Low contributor</span>
                  : <span className="text-secondary small">{s.raters} raters</span>}
              </td>
            </>
          )}
        </tr>
      ))}
    </>
  );
}

function ResultTable({ students, required }: { students: StudentResult[]; required: number }) {
  return (
    <div className="table-responsive">
      <table className="table table-sm align-middle mb-0">
        <thead>
          <tr>
            <th>Student</th>
            <th>Average</th>
            <th>Contribution</th>
            <th>Reliability</th>
            <th>Communication</th>
            <th>Quality</th>
            <th>Status</th>
          </tr>
        </thead>
        <tbody>
          <ResultRows students={students} required={required} />
        </tbody>
      </table>
    </div>
  );
}

// F9: a supervisor sees combined peer results only. Who gave which rating is never available.
export default function SupervisorPeerEvaluationPage({ user, authChecked }: Props) {
  const isSupervisor = user?.role === 'SUPERVISOR';
  const [groups, setGroups] = useState<GroupResult[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [openGroup, setOpenGroup] = useState<number | null>(null);

  const load = useCallback(async () => {
    try {
      setGroups(await peerEvaluationApi.forSupervisor());
      setError(null);
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (isSupervisor) void load();
  }, [isSupervisor, load]);

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isSupervisor) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Peer ratings</h1>
        <p className="text-secondary mb-0">This page is for supervisors.</p>
      </div>
    );
  }
  if (loading) return <p className="text-secondary">Loading...</p>;

  return (
    <div className="d-flex flex-column gap-3">
      <div>
        <h1 className="h3 mb-1">Peer contribution results</h1>
        <p className="text-secondary mb-0">
          Combined ratings from group members, on a scale of 1 to 5. Individual ratings and who gave them are
          confidential. A result appears once enough teammates have rated, and students averaging below{' '}
          {LOW_AVERAGE.toFixed(1)} are flagged.
        </p>
      </div>

      {error && <div className="alert alert-danger mb-0">{error}</div>}
      {groups.length === 0 && !error && (
        <div className="tm-card p-4 text-secondary">You have no active groups yet.</div>
      )}

      {groups.map((g) => (
        <article key={g.groupId} className="tm-card p-3">
          <div className="d-flex flex-wrap justify-content-between gap-2">
            <div>
              <h2 className="h5 mb-1">Group {g.groupId}</h2>
              <div className="small text-secondary">
                {TRACK_LABELS[g.track]} &middot; {g.semester} &middot; {g.memberCount} members
              </div>
            </div>
            <div>
              {g.flaggedCount > 0
                ? <span className="badge text-bg-danger">{g.flaggedCount} low contributor{g.flaggedCount === 1 ? '' : 's'}</span>
                : <span className="badge text-bg-success">No low contributors</span>}
            </div>
          </div>

          {g.memberCount < 2 && (
            <div className="small text-secondary mt-2">Peer ratings are only used in groups of two or more.</div>
          )}

          <h3 className="h6 mt-3">Overall</h3>
          <ResultTable students={g.overall} required={g.requiredRaters} />

          <button type="button" className="btn btn-outline-secondary btn-sm mt-3"
                  onClick={() => setOpenGroup(openGroup === g.groupId ? null : g.groupId)}>
            {openGroup === g.groupId ? 'Hide milestones' : `Show by milestone (${g.milestones.length})`}
          </button>

          {openGroup === g.groupId && (
            <div className="mt-3 d-flex flex-column gap-3">
              {g.milestones.length === 0 && <div className="small text-secondary">No milestone has been rated yet.</div>}
              {g.milestones.map((m) => (
                <div key={m.milestoneId}>
                  <h4 className="h6 mb-1">
                    {m.title}{' '}
                    <span className="small text-secondary">
                      ({m.raterCount} of {m.memberCount} members rated)
                    </span>
                  </h4>
                  <ResultTable students={m.students} required={g.requiredRaters} />
                </div>
              ))}
            </div>
          )}
        </article>
      ))}
    </div>
  );
}
