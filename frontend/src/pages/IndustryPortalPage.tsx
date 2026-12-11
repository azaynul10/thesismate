import { FormEvent, useCallback, useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { ApiError } from '../api/client';
import {
  EvaluationInput,
  Portal,
  WEEK_STATE_CLASS,
  WEEK_STATE_LABEL,
  formatDate,
  internshipApi,
} from '../api/internship';

const CRITERIA: { key: 'technical' | 'communication' | 'professionalism' | 'initiative'; label: string }[] = [
  { key: 'technical', label: 'Technical skills' },
  { key: 'communication', label: 'Communication' },
  { key: 'professionalism', label: 'Professionalism and reliability' },
  { key: 'initiative', label: 'Initiative and learning' },
];

/** The industry supervisor's page. No account: the link itself is the credential. */
export default function IndustryPortalPage() {
  const { token = '' } = useParams();
  const [portal, setPortal] = useState<Portal | null>(null);
  const [loading, setLoading] = useState(true);
  const [invalid, setInvalid] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [ratings, setRatings] = useState<Record<string, string>>({
    technical: '', communication: '', professionalism: '', initiative: '',
  });
  const [comment, setComment] = useState('');

  const load = useCallback(async () => {
    try {
      setPortal(await internshipApi.portal(token));
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) {
        setInvalid(true);
      } else {
        setError('Something went wrong. Please try again.');
      }
    } finally {
      setLoading(false);
    }
  }, [token]);

  useEffect(() => {
    void load();
  }, [load]);

  async function handleVerify(entryId: number, weekNumber: number) {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      setPortal(await internshipApi.verify(token, entryId));
      setNotice(`Week ${weekNumber} verified. It is now locked.`);
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) setInvalid(true);
      else setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  async function handleEvaluate(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setNotice(null);
    const input: EvaluationInput = {
      technical: Number(ratings.technical),
      communication: Number(ratings.communication),
      professionalism: Number(ratings.professionalism),
      initiative: Number(ratings.initiative),
      comment: comment.trim(),
    };
    try {
      setPortal(await internshipApi.evaluate(token, input));
      setNotice('Your evaluation was submitted. Thank you.');
    } catch (err) {
      if (err instanceof ApiError && err.status === 404) setInvalid(true);
      else setError(err instanceof ApiError ? err.message : 'Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  if (loading) return <p className="text-secondary">Loading...</p>;

  if (invalid || !portal) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">This link cannot be used</h1>
        <p className="text-secondary mb-0">
          {error ?? 'This link is not valid or has expired. Please ask the intern or the university to send you a new one.'}
        </p>
      </div>
    );
  }

  const allRated = CRITERIA.every((c) => ratings[c.key] !== '');

  return (
    <div className="d-flex flex-column gap-3">
      <div>
        <h1 className="h3 mb-1">Internship verification</h1>
        <p className="text-secondary mb-0">
          {portal.industrySupervisorName}, you are verifying the logbook of <strong>{portal.studentName}</strong> at{' '}
          {portal.companyName} ({portal.jobRole}, {formatDate(portal.startDate)} to {formatDate(portal.endDate)}).
          This link works until {new Date(portal.linkExpiresAt).toLocaleString()}.
        </p>
      </div>
      <div aria-live="polite">
        {error && <div className="alert alert-danger mb-0" role="alert">{error}</div>}
        {notice && <div className="alert alert-success mb-0">{notice}</div>}
      </div>

      <h2 className="h5 mb-0">Weekly logbook</h2>
      {portal.weeks.map((week) => (
        <article key={week.weekNumber} className="tm-card p-3">
          <div className="d-flex flex-wrap justify-content-between gap-2">
            <div>
              <strong>Week {week.weekNumber}</strong>{' '}
              <span className="text-secondary small">
                {formatDate(week.startDate)} to {formatDate(week.endDate)}
              </span>
            </div>
            <span className={`badge align-self-start ${WEEK_STATE_CLASS[week.state]}`}>
              {WEEK_STATE_LABEL[week.state]}
            </span>
          </div>
          {week.tasks !== null && (
            <div className="mt-2 small">
              <div><strong>Tasks:</strong> <span style={{ whiteSpace: 'pre-wrap' }}>{week.tasks}</span></div>
              <div><strong>Hours:</strong> {week.hours}</div>
              <div><strong>Learning:</strong> <span style={{ whiteSpace: 'pre-wrap' }}>{week.learning}</span></div>
            </div>
          )}
          {week.state === 'MISSING' && (
            <p className="small text-secondary mb-0 mt-2">The intern has not written this week yet.</p>
          )}
          {week.canVerify && week.entryId !== null && (
            <button type="button" className="btn btn-success btn-sm mt-2" disabled={busy}
                    onClick={() => void handleVerify(week.entryId as number, week.weekNumber)}>
              Verify week {week.weekNumber}
            </button>
          )}
        </article>
      ))}

      <h2 className="h5 mb-0">Final evaluation</h2>
      <section className="tm-card p-3">
        <p className="small text-secondary">{portal.evaluationNote}</p>
        {portal.canEvaluate && (
          <form onSubmit={(e) => void handleEvaluate(e)}>
            {CRITERIA.map((c) => (
              <div key={c.key} className="mb-2">
                <label htmlFor={`rating-${c.key}`} className="form-label small mb-1">{c.label}</label>
                <select id={`rating-${c.key}`} className="form-select form-select-sm" style={{ maxWidth: '16rem' }}
                        value={ratings[c.key]} required
                        onChange={(e) => setRatings({ ...ratings, [c.key]: e.target.value })}>
                  <option value="">Choose 1 to 5</option>
                  <option value="5">5 Excellent</option>
                  <option value="4">4 Good</option>
                  <option value="3">3 Satisfactory</option>
                  <option value="2">2 Needs improvement</option>
                  <option value="1">1 Poor</option>
                </select>
              </div>
            ))}
            <label htmlFor="evaluation-comment" className="form-label small mb-1">Comment (optional)</label>
            <textarea id="evaluation-comment" className="form-control form-control-sm mb-3" rows={3} maxLength={2000}
                      value={comment} onChange={(e) => setComment(e.target.value)} />
            <button type="submit" className="btn btn-primary btn-sm" disabled={busy || !allRated}>
              Submit evaluation
            </button>
            <p className="small text-secondary mb-0 mt-2">
              The evaluation can be submitted once and cannot be changed afterwards.
            </p>
          </form>
        )}
      </section>
    </div>
  );
}
