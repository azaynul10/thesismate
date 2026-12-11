import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { RateableSupervision, ratingsApi } from '../api/ratings';
import { ROLE_LABELS } from '../api/supervision';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

export default function FeedbackPage({ user, authChecked }: Props) {
  const [items, setItems] = useState<RateableSupervision[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [openId, setOpenId] = useState<number | null>(null);
  const [score, setScore] = useState(0);
  const [comment, setComment] = useState('');

  const isStudent = user?.role === 'STUDENT';

  const load = useCallback(async () => {
    try {
      setItems(await ratingsApi.rateable());
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (isStudent) void load();
  }, [isStudent, load]);

  async function handleSubmit(e: FormEvent, item: RateableSupervision) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await ratingsApi.rate(item.allocationId, score, comment.trim());
      setNotice(`Your rating for ${item.supervisorName} was saved.`);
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
  if (!isStudent) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Supervisor feedback</h1>
        <p className="text-secondary mb-0">This page is for students. Your role is {user.role}.</p>
      </div>
    );
  }

  return (
    <div className="d-flex flex-column gap-3">
      <div>
        <h1 className="h3 mb-1">Supervisor feedback</h1>
        <p className="text-secondary mb-0">
          You can rate a supervisor once, after your supervision with them is formally completed.
        </p>
      </div>

      <div aria-live="polite">
        {error && <div className="alert alert-danger mb-0" role="alert">{error}</div>}
        {notice && <div className="alert alert-success mb-0">{notice}</div>}
      </div>

      {loading ? (
        <p className="text-secondary">Loading...</p>
      ) : items.length === 0 ? (
        <div className="tm-card p-4 text-center text-secondary">You have no supervisions yet.</div>
      ) : (
        items.map((item) => (
          <article key={item.allocationId} className="tm-card p-4">
            <div className="d-flex flex-wrap justify-content-between align-items-start gap-2">
              <div>
                <h2 className="h5 mb-1">{item.supervisorName}</h2>
                <div className="small text-secondary">
                  {ROLE_LABELS[item.role]} &middot; {item.semester} &middot;{' '}
                  <Link to={`/ratings/${item.supervisorId}`}>See ratings</Link>
                </div>
              </div>
              <span className={`badge ${item.completed ? 'text-bg-success' : 'text-bg-secondary'}`}>
                {item.completed ? 'Completed' : 'In progress'}
              </span>
            </div>
            <div className="small mt-2">{item.note}</div>

            {item.canRate && openId !== item.allocationId && (
              <button type="button" className="btn btn-primary btn-sm mt-3"
                      onClick={() => { setOpenId(item.allocationId); setScore(0); setComment(''); }}>
                Rate this supervisor
              </button>
            )}

            {item.canRate && openId === item.allocationId && (
              <form className="mt-3" onSubmit={(e) => void handleSubmit(e, item)}>
                <fieldset className="mb-2">
                  <legend className="form-label small mb-1">Score</legend>
                  <div className="d-flex gap-1">
                    {[1, 2, 3, 4, 5].map((n) => (
                      <button key={n} type="button" aria-label={`${n} star${n === 1 ? '' : 's'}`}
                              aria-pressed={score === n}
                              className={`btn btn-sm ${n <= score ? 'btn-warning' : 'btn-outline-secondary'}`}
                              onClick={() => setScore(n)}>
                        ★
                      </button>
                    ))}
                  </div>
                </fieldset>
                <label htmlFor={`fb-comment-${item.allocationId}`} className="form-label small">
                  Comment (optional, shown without your name)
                </label>
                <textarea id={`fb-comment-${item.allocationId}`} className="form-control mb-2" rows={3}
                          maxLength={1000} value={comment} onChange={(e) => setComment(e.target.value)} />
                <div className="d-flex gap-2">
                  <button type="submit" className="btn btn-primary btn-sm" disabled={busy || score === 0}>
                    Submit rating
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
