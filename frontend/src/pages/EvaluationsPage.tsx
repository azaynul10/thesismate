import { useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { Assignment, GroupEvaluation, evaluationsApi } from '../api/evaluations';
import EvaluationResult, { groupTitle, phaseTitle } from '../components/EvaluationResult';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

const messageOf = (e: unknown) => (e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');

function ScoreForm({ a, busy, onSubmit }: {
  a: Assignment;
  busy: boolean;
  onSubmit: (points: Record<string, number>, convinced: boolean, comment: string) => void;
}) {
  const [points, setPoints] = useState<Record<string, string>>({});
  const [convinced, setConvinced] = useState<boolean | null>(null);
  const [comment, setComment] = useState('');
  const total = a.rubric.reduce((sum, c) => sum + (Number(points[c.key]) || 0), 0);

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        if (convinced === null || !window.confirm('Submit these scores? They cannot be changed afterwards.')) return;
        onSubmit(Object.fromEntries(a.rubric.map((c) => [c.key, Number(points[c.key])])), convinced, comment);
      }}
    >
      {a.rubric.map((c) => {
        const id = `score-${a.panelId}-${c.key}`;
        return (
          <div className="row align-items-center mb-2" key={c.key}>
            <label htmlFor={id} className="col-8 col-form-label">
              {c.label} <span className="text-secondary small d-block">{c.description}</span>
            </label>
            <div className="col-4">
              <div className="input-group">
                <input id={id} type="number" className="form-control" min={0} max={c.maxPoints} step={1} required
                  value={points[c.key] ?? ''} onChange={(e) => setPoints({ ...points, [c.key]: e.target.value })} />
                <span className="input-group-text">/ {c.maxPoints}</span>
              </div>
            </div>
          </div>
        );
      })}
      <p className="text-end mb-3">Total: <strong>{total}%</strong></p>
      <fieldset className="mb-3">
        <legend className="form-label fs-6">Are you convinced that the work of this phase is complete?</legend>
        {[true, false].map((v) => (
          <div className="form-check form-check-inline" key={String(v)}>
            <input type="radio" className="form-check-input" name={`conv-${a.panelId}`} id={`conv-${a.panelId}-${v}`} required
              checked={convinced === v} onChange={() => setConvinced(v)} />
            <label className="form-check-label" htmlFor={`conv-${a.panelId}-${v}`}>{v ? 'Yes' : 'No'}</label>
          </div>
        ))}
        <div className="small text-secondary">
          The phase is marked Incomplete unless most of the panel is convinced.
        </div>
      </fieldset>
      <label htmlFor={`com-${a.panelId}`} className="form-label">
        Comment for the group {convinced === false ? '' : <span className="text-secondary">(optional)</span>}
      </label>
      <textarea id={`com-${a.panelId}`} className="form-control mb-3" rows={3} maxLength={2000} required={convinced === false}
        value={comment} onChange={(e) => setComment(e.target.value)} />
      <button type="submit" className="btn btn-primary" disabled={busy}>Submit scores</button>
    </form>
  );
}

export default function EvaluationsPage({ user, authChecked }: Props) {
  const role = user?.role;
  const isFaculty = role === 'EVALUATOR' || role === 'SUPERVISOR' || role === 'CHAIRPERSON';
  const isSupervisor = role === 'SUPERVISOR';
  const [mine, setMine] = useState<Assignment[] | null>(null);
  const [supervised, setSupervised] = useState<GroupEvaluation[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const load = useCallback(async () => {
    try {
      setMine(await evaluationsApi.mine());
      if (isSupervisor) setSupervised(await evaluationsApi.supervised());
    } catch (e) {
      setError(messageOf(e));
    }
  }, [isSupervisor]);

  useEffect(() => {
    if (isFaculty) void load();
  }, [isFaculty, load]);

  async function submit(a: Assignment, points: Record<string, number>, convinced: boolean, comment: string) {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      const done = await evaluationsApi.submit(a.panelId, points, convinced, comment);
      setNotice(done.result ? 'Scores submitted. You were the last one, so the result is released.' : 'Scores submitted and locked.');
      await load();
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setBusy(false);
    }
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (role === 'STUDENT') return <Navigate to="/evaluation" replace />;
  if (role === 'COORDINATOR') return <Navigate to="/coordinator/evaluation-panels" replace />;
  if (!mine) return error ? <div className="alert alert-danger">{error}</div> : <p className="text-secondary">Loading...</p>;

  const todo = mine.filter((a) => !a.submitted);
  const sent = mine.filter((a) => a.submitted);

  return (
    <div>
      <h1 className="h3 mb-3">Evaluations</h1>
      <div aria-live="polite">
        {error && <div className="alert alert-danger" role="alert">{error}</div>}
        {notice && <div className="alert alert-success" role="status">{notice}</div>}
      </div>

      <section aria-label="To score" className="mb-4">
        <h2 className="h5">To score</h2>
        {todo.length === 0 && <p className="text-secondary">You have nothing to score.</p>}
        {todo.map((a) => (
          <article key={a.panelId} className="tm-card p-3 mb-2">
            <strong>{phaseTitle(a.phase, a.attempt)}</strong>
            <div className="text-secondary mb-3">{groupTitle(a.group)}</div>
            <ScoreForm a={a} busy={busy} onSubmit={(p, c, t) => void submit(a, p, c, t)} />
          </article>
        ))}
      </section>

      {sent.length > 0 && (
        <section aria-label="Submitted" className="mb-4">
          <h2 className="h5">Submitted</h2>
          {sent.map((a) => (
            <article key={a.panelId} className="tm-card p-3 mb-2">
              <strong>{phaseTitle(a.phase, a.attempt)}</strong>
              <div className="text-secondary mb-2">{groupTitle(a.group)}</div>
              <p className="mb-2">
                Your score: <strong>{Object.values(a.myPoints ?? {}).reduce((x, y) => x + y, 0)}%</strong>
                {a.convinced === false && ', not convinced'}
              </p>
              {a.result ? <EvaluationResult result={a.result} /> : (
                <p className="small text-secondary mb-0">{a.submittedCount} of {a.evaluatorCount} evaluators have submitted.</p>
              )}
            </article>
          ))}
        </section>
      )}

      {isSupervisor && (
        <section aria-label="Groups you supervise">
          <h2 className="h5">Groups you supervise</h2>
          {supervised.length === 0 && <p className="text-secondary">No evaluations yet.</p>}
          {supervised.map((g) => (
            <article key={g.panelId} className="tm-card p-3 mb-2">
              <strong>{phaseTitle(g.phase, g.attempt)}</strong>
              <div className="text-secondary mb-2">{groupTitle(g.group)}</div>
              {g.result ? <EvaluationResult result={g.result} /> : (
                <p className="small text-secondary mb-0">{g.submittedCount} of {g.evaluatorCount} evaluators have submitted.</p>
              )}
            </article>
          ))}
        </section>
      )}
    </div>
  );
}
