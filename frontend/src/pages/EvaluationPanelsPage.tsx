import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { CoordinatorEvaluations, Panel, PHASE_NAMES, evaluationsApi } from '../api/evaluations';
import EvaluationResult, { groupTitle, phaseTitle } from '../components/EvaluationResult';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

const messageOf = (e: unknown) => (e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');

function toggle(list: number[], id: number): number[] {
  return list.includes(id) ? list.filter((x) => x !== id) : [...list, id];
}

export default function EvaluationPanelsPage({ user, authChecked }: Props) {
  const isCoordinator = user?.role === 'COORDINATOR';
  const [data, setData] = useState<CoordinatorEvaluations | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [groupId, setGroupId] = useState('');
  const [chosen, setChosen] = useState<number[]>([]);
  const [editing, setEditing] = useState<{ panelId: number; ids: number[] } | null>(null);

  const load = useCallback(async () => {
    try {
      setData(await evaluationsApi.overview());
    } catch (e) {
      setError(messageOf(e));
    }
  }, []);

  useEffect(() => {
    if (isCoordinator) void load();
  }, [isCoordinator, load]);

  async function run(action: () => Promise<unknown>, success: string) {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await action();
      setNotice(success);
      setGroupId('');
      setChosen([]);
      setEditing(null);
      await load();
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setBusy(false);
    }
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isCoordinator) return <Navigate to="/evaluations" replace />;
  if (!data) return error ? <div className="alert alert-danger">{error}</div> : <p className="text-secondary">Loading...</p>;

  const ready = data.groups.filter((g) => g.nextPhase);
  const waiting = data.groups.filter((g) => !g.nextPhase);
  const selected = ready.find((g) => String(g.group.id) === groupId);
  const open = data.panels.filter((p) => !p.result);
  const released = data.panels.filter((p) => p.result);
  const countOk = (n: number) => n >= data.minEvaluators && n <= data.maxEvaluators;

  function create(e: FormEvent) {
    e.preventDefault();
    if (!selected?.nextPhase) return;
    void run(() => evaluationsApi.create(selected.group.id, selected.nextPhase!, chosen), 'Panel created. The evaluators have been told.');
  }

  function evaluatorBoxes(prefix: string, ids: number[], blocked: number[], locked: number[], onToggle: (id: number) => void) {
    return data!.evaluators.map((p) => {
      const isBlocked = blocked.includes(p.id);
      const isLocked = locked.includes(p.id);
      return (
        <div className="form-check" key={p.id}>
          <input type="checkbox" className="form-check-input" id={`${prefix}-${p.id}`} checked={ids.includes(p.id)}
            disabled={isBlocked || isLocked} onChange={() => onToggle(p.id)} />
          <label className="form-check-label" htmlFor={`${prefix}-${p.id}`}>
            {p.fullName} <span className="text-secondary">({p.role.toLowerCase()})</span>
            {isBlocked && <span className="text-secondary">, supervises this group</span>}
            {isLocked && <span className="text-secondary">, already submitted</span>}
          </label>
        </div>
      );
    });
  }

  function openPanel(p: Panel) {
    const supervisors = data!.groups.find((g) => g.group.id === p.group.id)?.supervisorIds ?? [];
    const done = p.evaluators.filter((x) => x.submitted).map((x) => x.userId);
    const isEditing = editing?.panelId === p.id;
    return (
      <article key={p.id} className="tm-card p-3 mb-2">
        <strong>{phaseTitle(p.phase, p.attempt)}</strong>
        <div className="text-secondary mb-2">{groupTitle(p.group)}</div>
        {!isEditing && (
          <>
            <ul className="mb-2">
              {p.evaluators.map((x) => (
                <li key={x.userId}>{x.fullName}: {x.submitted ? 'submitted' : 'waiting'}</li>
              ))}
            </ul>
            <button type="button" className="btn btn-outline-primary btn-sm"
              onClick={() => setEditing({ panelId: p.id, ids: p.evaluators.map((x) => x.userId) })}>Change evaluators</button>
          </>
        )}
        {isEditing && (
          <form onSubmit={(e) => {
            e.preventDefault();
            void run(() => evaluationsApi.changeEvaluators(p.id, editing.ids), 'Evaluators updated.');
          }}>
            {evaluatorBoxes(`edit-${p.id}`, editing.ids, supervisors, done, (id) => setEditing({ panelId: p.id, ids: toggle(editing.ids, id) }))}
            <button type="submit" className="btn btn-primary btn-sm mt-2 me-2" disabled={busy || !countOk(editing.ids.length)}>Save evaluators</button>
            <button type="button" className="btn btn-outline-secondary btn-sm mt-2" onClick={() => setEditing(null)}>Back</button>
          </form>
        )}
      </article>
    );
  }

  return (
    <div>
      <h1 className="h3 mb-3">Evaluation panels</h1>
      <div aria-live="polite">
        {error && <div className="alert alert-danger" role="alert">{error}</div>}
        {notice && <div className="alert alert-success" role="status">{notice}</div>}
      </div>

      <form className="tm-card p-3 mb-4" onSubmit={create}>
        <h2 className="h5 mb-3">Create a panel</h2>
        {ready.length === 0 ? (
          <p className="text-secondary mb-0">No group is ready for an evaluation.</p>
        ) : (
          <>
            <div className="mb-3">
              <label htmlFor="ep-group" className="form-label">Group</label>
              <select id="ep-group" className="form-select" value={groupId} required
                onChange={(e) => { setGroupId(e.target.value); setChosen([]); }}>
                <option value="">Choose a group</option>
                {ready.map((g) => (
                  <option key={g.group.id} value={g.group.id}>
                    {groupTitle(g.group)} ({g.group.semester}), {phaseTitle(g.nextPhase!, g.attempt)}
                  </option>
                ))}
              </select>
            </div>
            {selected && (
              <fieldset className="mb-3">
                <legend className="form-label fs-6">
                  Evaluators for {PHASE_NAMES[selected.nextPhase!]} (choose {data.minEvaluators} to {data.maxEvaluators})
                </legend>
                {evaluatorBoxes('new', chosen, selected.supervisorIds, [], (id) => setChosen(toggle(chosen, id)))}
              </fieldset>
            )}
            <button type="submit" className="btn btn-primary" disabled={busy || !selected || !countOk(chosen.length)}>Create panel</button>
          </>
        )}
        {waiting.length > 0 && (
          <details className="mt-3">
            <summary>Groups that cannot be evaluated now ({waiting.length})</summary>
            <ul className="mb-0 mt-2">
              {waiting.map((g) => <li key={g.group.id}>{groupTitle(g.group)}: {g.note}</li>)}
            </ul>
          </details>
        )}
      </form>

      <section aria-label="Panels still scoring" className="mb-4">
        <h2 className="h5">Still scoring</h2>
        <p className="small text-secondary">Scores stay hidden until every evaluator has submitted.</p>
        {open.length === 0 && <p className="text-secondary">No open panels.</p>}
        {open.map(openPanel)}
      </section>

      <section aria-label="Released results">
        <h2 className="h5">Released results</h2>
        {released.length === 0 && <p className="text-secondary">No results yet.</p>}
        {released.map((p) => (
          <article key={p.id} className="tm-card p-3 mb-2">
            <strong>{phaseTitle(p.phase, p.attempt)}</strong>
            <div className="text-secondary mb-2">{groupTitle(p.group)}</div>
            <EvaluationResult result={p.result!} />
            <p className="small text-secondary mt-2 mb-0">
              {p.evaluators.map((x) => `${x.fullName}: ${x.totalPercent}%${x.convinced ? '' : ' (not convinced)'}`).join(' · ')}
            </p>
          </article>
        ))}
      </section>
    </div>
  );
}
