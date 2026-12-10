import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { Group, TRACK_LABELS, groupsApi } from '../api/groups';
import { MatchResult, matchingApi } from '../api/matching';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

function parseInterests(input: string): string[] {
  return input.split(',').map((s) => s.trim()).filter(Boolean);
}

export default function MatchesPage({ user, authChecked }: Props) {
  const [group, setGroup] = useState<Group | null>(null);
  const [noGroup, setNoGroup] = useState(false);
  const [interestsInput, setInterestsInput] = useState('');
  const [result, setResult] = useState<MatchResult | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const isStudent = user?.role === 'STUDENT';

  const run = useCallback(async (g: Group, interests: string[]) => {
    setLoading(true);
    setError(null);
    try {
      setResult(await matchingApi.matches(g.id, interests));
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!isStudent) return;
    groupsApi.myGroup()
      .then((g) => {
        setGroup(g);
        void run(g, []);
      })
      .catch((e: unknown) => {
        if (e instanceof ApiError && e.status === 404) setNoGroup(true);
        else setError(messageOf(e));
        setLoading(false);
      });
  }, [isStudent, run]);

  function handleSubmit(e: FormEvent) {
    e.preventDefault();
    if (group) void run(group, parseInterests(interestsInput));
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isStudent) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Supervisor matches</h1>
        <p className="text-secondary mb-0">This page is for students. Your role is {user.role}.</p>
      </div>
    );
  }
  if (noGroup) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Supervisor matches</h1>
        <p className="text-secondary mb-2">Create or join a group first, then come back for your ranked matches.</p>
        <Link to="/groups" className="btn btn-primary btn-sm">Go to My Group</Link>
      </div>
    );
  }

  return (
    <div className="d-flex flex-column gap-3">
      <div>
        <h1 className="h3 mb-1">Supervisor matches</h1>
        <p className="text-secondary mb-0">
          Eligible supervisors for your {group ? TRACK_LABELS[group.track] : ''} group in {group?.semester}, ranked by a
          fixed formula. Every score is broken down so you can see why.
        </p>
      </div>

      <form onSubmit={handleSubmit} className="tm-card p-3">
        <label htmlFor="match-interests" className="form-label small fw-semibold mb-1">
          Your group&apos;s research interests (comma separated)
        </label>
        <div className="d-flex gap-2">
          <input id="match-interests" className="form-control" placeholder="e.g. Machine Learning, NLP"
                 value={interestsInput} onChange={(e) => setInterestsInput(e.target.value)} />
          <button type="submit" className="btn btn-primary" disabled={loading || !group}>Rank</button>
        </div>
        {result && <div className="small text-secondary mt-2">{result.formula}</div>}
      </form>

      <div aria-live="polite">
        {error && <div className="alert alert-danger mb-0" role="alert">{error}</div>}
      </div>

      {loading ? (
        <p className="text-secondary">Ranking...</p>
      ) : result && (
        <>
          {result.ranked.length === 0 ? (
            <div className="tm-card p-4 text-center text-secondary">
              No eligible supervisor right now. See the excluded list below.
            </div>
          ) : (
            result.ranked.map((m) => (
              <article key={m.supervisorId} className="tm-card p-4">
                <div className="d-flex flex-wrap justify-content-between align-items-start gap-2">
                  <div>
                    <h2 className="h5 mb-1">#{m.rank} {m.fullName}</h2>
                    <div className="small text-secondary">
                      {m.officeRoom ?? 'Room TBD'} &middot; {m.remainingSlots} of {m.capacity} slots free &middot;{' '}
                      {m.pendingRequests} pending request{m.pendingRequests === 1 ? '' : 's'}
                    </div>
                  </div>
                  <span className="badge text-bg-primary fs-6">{m.score} / 100</span>
                </div>

                <div className="progress mt-2" style={{ height: '6px' }} aria-hidden="true">
                  <div className="progress-bar" style={{ width: `${m.score}%` }} />
                </div>

                <div className="d-flex flex-wrap gap-1 mt-3">
                  {m.researchAreas.map((a) => (
                    <span key={a} className={`tm-chip ${m.matchedInterests.some((i) => i.toLowerCase() === a.toLowerCase()) ? 'tm-chip-active' : ''}`}>
                      {a}
                    </span>
                  ))}
                </div>

                <table className="table table-sm small mt-3 mb-0">
                  <caption className="visually-hidden">Score breakdown for {m.fullName}</caption>
                  <thead>
                    <tr><th scope="col">Factor</th><th scope="col">Weight</th><th scope="col">Value</th><th scope="col">Points</th><th scope="col">Why</th></tr>
                  </thead>
                  <tbody>
                    {m.breakdown.map((p) => (
                      <tr key={p.factor}>
                        <td>{p.factor}</td>
                        <td>{Math.round(p.weight * 100)}%</td>
                        <td>{p.value.toFixed(2)}</td>
                        <td>{p.points.toFixed(1)}</td>
                        <td>{p.explanation}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </article>
            ))
          )}

          {result.excluded.length > 0 && (
            <details className="tm-card p-3">
              <summary className="small fw-semibold">Not eligible ({result.excluded.length})</summary>
              <ul className="small mt-2 mb-0">
                {result.excluded.map((x) => (
                  <li key={x.supervisorId}><strong>{x.fullName}</strong>: {x.reason}</li>
                ))}
              </ul>
            </details>
          )}

          <p className="small text-secondary mb-0">
            Ready to ask someone? Send a pitch from the <Link to="/groups/supervision">Supervision</Link> page.
          </p>
        </>
      )}
    </div>
  );
}
