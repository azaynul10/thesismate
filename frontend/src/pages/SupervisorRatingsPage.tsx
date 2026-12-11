import { useEffect, useState } from 'react';
import { Link, Navigate, useParams } from 'react-router-dom';
import { ApiError } from '../api/client';
import { RatingSummary, ratingsApi, stars } from '../api/ratings';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

export default function SupervisorRatingsPage({ user, authChecked }: Props) {
  const { supervisorId } = useParams();
  const [summary, setSummary] = useState<RatingSummary | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!user || !supervisorId) return;
    ratingsApi.summary(Number(supervisorId))
      .then(setSummary)
      .catch((e: unknown) => setError(e instanceof ApiError ? e.message : 'Failed to load ratings.'));
  }, [user, supervisorId]);

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;

  return (
    <div className="d-flex flex-column gap-3">
      <Link to="/supervisors" className="small">&larr; Supervisor directory</Link>
      {error && <div className="alert alert-danger mb-0" role="alert">{error}</div>}
      {summary && (
        <>
          <div className="tm-card p-4">
            <h1 className="h4 mb-1">{summary.supervisorName}</h1>
            {summary.averageScore !== null ? (
              <div className="d-flex align-items-center gap-2">
                <span className="fs-3 fw-semibold">{summary.averageScore.toFixed(1)}</span>
                <span className="text-warning fs-5" aria-hidden="true">{stars(Math.round(summary.averageScore))}</span>
              </div>
            ) : (
              <div className="badge text-bg-light border text-dark">No average yet</div>
            )}
            <div className="small text-secondary mt-1">{summary.note}</div>
          </div>

          {summary.comments.length > 0 && (
            <div className="tm-card p-4">
              <h2 className="h6 mb-3">Verified comments (anonymous)</h2>
              <ul className="list-unstyled mb-0 d-flex flex-column gap-2">
                {summary.comments.map((c, i) => (
                  <li key={i} className="border rounded p-2">
                    <div className="text-warning small" aria-label={`${c.score} out of 5`}>{stars(c.score)}</div>
                    <div className="small">{c.comment}</div>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </>
      )}
    </div>
  );
}
