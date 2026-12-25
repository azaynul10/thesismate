import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { AcceptanceOverview, TestCase, TestCaseInput, acceptanceApi } from '../api/acceptance';
import { ApiError } from '../api/client';
import { PHASE_NAMES } from '../api/evaluations';
import { groupsApi } from '../api/groups';
import { Phase } from '../api/submissions';
import DemoSummary, { CaseText, ResultBadge } from '../components/DemoSummary';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

function messageOf(e: unknown): string {
  if (e instanceof ApiError) {
    const details = Object.values(e.fieldErrors);
    return details.length > 0 ? `${e.message}: ${details.join(', ')}` : e.message;
  }
  return 'Something went wrong. Please try again.';
}

function CaseForm({ id, initial, busy, onSave, onBack }: {
  id: string;
  initial?: TestCase;
  busy: boolean;
  onSave: (input: TestCaseInput) => void;
  onBack: () => void;
}) {
  const [title, setTitle] = useState(initial?.title ?? '');
  const [steps, setSteps] = useState(initial?.steps ?? '');
  const [expectedResult, setExpected] = useState(initial?.expectedResult ?? '');
  return (
    <form
      className="border rounded p-3 my-2"
      onSubmit={(e) => {
        e.preventDefault();
        onSave({ title, steps, expectedResult });
      }}
    >
      <label htmlFor={`${id}-t`} className="form-label">Test case</label>
      <input id={`${id}-t`} className="form-control mb-2" maxLength={180} required value={title} onChange={(e) => setTitle(e.target.value)} />
      <label htmlFor={`${id}-s`} className="form-label">Steps</label>
      <textarea id={`${id}-s`} className="form-control mb-2" rows={3} maxLength={4000} required value={steps} onChange={(e) => setSteps(e.target.value)} />
      <label htmlFor={`${id}-e`} className="form-label">Expected result</label>
      <textarea id={`${id}-e`} className="form-control mb-2" rows={2} maxLength={2000} required value={expectedResult} onChange={(e) => setExpected(e.target.value)} />
      <button type="submit" className="btn btn-primary btn-sm me-2" disabled={busy}>Save test case</button>
      <button type="button" className="btn btn-outline-secondary btn-sm" onClick={onBack}>Back</button>
    </form>
  );
}

export default function AcceptanceTestsPage({ user, authChecked }: Props) {
  const isStudent = user?.role === 'STUDENT';
  const [data, setData] = useState<AcceptanceOverview | null>(null);
  const [noGroup, setNoGroup] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [newRequirement, setNewRequirement] = useState('');
  // which form is open: "new-<requirement id>" or "edit-<case id>"
  const [form, setForm] = useState<string | null>(null);
  const [phase, setPhase] = useState<Phase | ''>('');
  const [at, setAt] = useState('');
  const [location, setLocation] = useState('');

  const load = useCallback(async () => {
    try {
      const g = await groupsApi.myGroup();
      setData(await acceptanceApi.overview(g.id));
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) setNoGroup(true);
      else setError(messageOf(e));
    }
  }, []);

  useEffect(() => {
    if (isStudent) void load();
  }, [isStudent, load]);

  async function run(action: () => Promise<unknown>, success: string) {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await action();
      setNotice(success);
      setForm(null);
      await load();
      return true;
    } catch (e) {
      setError(messageOf(e));
      return false;
    } finally {
      setBusy(false);
    }
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isStudent) return <Navigate to="/demos" replace />;
  if (noGroup) return <p>You need a group first. <Link to="/groups">Go to My Group</Link>.</p>;
  if (!data) return error ? <div className="alert alert-danger">{error}</div> : <p className="text-secondary">Loading...</p>;

  const caseCount = data.requirements.reduce((n, r) => n + r.testCases.length, 0);

  async function addRequirement(e: FormEvent) {
    e.preventDefault();
    if (await run(() => acceptanceApi.addRequirement(data!.groupId, newRequirement), 'Requirement added.')) setNewRequirement('');
  }

  function schedule(e: FormEvent) {
    e.preventDefault();
    if (phase) void run(() => acceptanceApi.schedule(data!.groupId, phase, at, location), 'Demo scheduled.');
  }

  function rename(id: number, title: string) {
    const next = window.prompt('Requirement', title)?.trim();
    if (next && next !== title) void run(() => acceptanceApi.renameRequirement(id, next), 'Requirement updated.');
  }

  function scheduleForm() {
    if (!data!.canSchedule) return null;
    if (data!.releasedPhases.length === 0) {
      return <p className="text-secondary">Publish a release on the <Link to="/releases">Releases</Link> page before scheduling a demo.</p>;
    }
    if (caseCount === 0) return <p className="text-secondary">Write at least one test case before scheduling a demo.</p>;
    return (
      <form className="tm-card p-3 mb-3" onSubmit={schedule}>
        <h3 className="h6">Schedule a demo</h3>
        <div className="row g-3 align-items-end">
          <div className="col-md-3">
            <label htmlFor="ad-phase" className="form-label">Phase</label>
            <select id="ad-phase" className="form-select" required value={phase} onChange={(e) => setPhase(e.target.value as Phase)}>
              <option value="">Choose</option>
              {data!.releasedPhases.map((p) => <option key={p} value={p}>{PHASE_NAMES[p]}</option>)}
            </select>
          </div>
          <div className="col-md-4">
            <label htmlFor="ad-at" className="form-label">Time</label>
            <input id="ad-at" type="datetime-local" className="form-control" required value={at} onChange={(e) => setAt(e.target.value)} />
          </div>
          <div className="col-md-3">
            <label htmlFor="ad-loc" className="form-label">Room or link</label>
            <input id="ad-loc" className="form-control" maxLength={300} required value={location} onChange={(e) => setLocation(e.target.value)} />
          </div>
          <div className="col-md-2">
            <button type="submit" className="btn btn-primary w-100" disabled={busy}>Schedule</button>
          </div>
        </div>
      </form>
    );
  }

  return (
    <div>
      <h1 className="h3 mb-3">Acceptance tests</h1>
      <div aria-live="polite">
        {error && <div className="alert alert-danger" role="alert">{error}</div>}
        {notice && <div className="alert alert-success" role="status">{notice}</div>}
      </div>
      {data.notice && <div className="alert alert-secondary">{data.notice}</div>}

      {data.applicable && (
        <>
          <section aria-label="Requirements and test cases" className="mb-4">
            <h2 className="h5">Requirements and test cases</h2>
            {data.requirements.length === 0 && <p className="text-secondary">Add your first requirement, then write test cases for it.</p>}
            {data.requirements.map((r) => {
              const tested = r.testCases.some((c) => c.locked);
              return (
                <article key={r.id} className="tm-card p-3 mb-2">
                  <div className="d-flex flex-wrap justify-content-between gap-2">
                    <h3 className="h6 mb-2">R{r.number}. {r.title}</h3>
                    {data.canEdit && (
                      <div>
                        {!tested && <button type="button" className="btn btn-link btn-sm" onClick={() => rename(r.id, r.title)}>Edit</button>}
                        {r.testCases.length === 0 && (
                          <button type="button" className="btn btn-link btn-sm text-danger" disabled={busy}
                            onClick={() => void run(() => acceptanceApi.deleteRequirement(r.id), 'Requirement deleted.')}>Delete</button>
                        )}
                      </div>
                    )}
                  </div>
                  {r.testCases.map((c) => form === `edit-${c.id}` ? (
                    <CaseForm key={c.id} id={`c${c.id}`} initial={c} busy={busy} onBack={() => setForm(null)}
                      onSave={(input) => void run(() => acceptanceApi.updateTestCase(c.id, input), 'Test case updated.')} />
                  ) : (
                    <div key={c.id} className="border-top py-2">
                      <div className="d-flex flex-wrap justify-content-between gap-2">
                        <strong>{c.title}</strong>
                        {c.locked && <span className="badge text-bg-light border text-dark align-self-start">Tested at a demo</span>}
                        {data.canEdit && !c.locked && (
                          <div>
                            <button type="button" className="btn btn-link btn-sm" onClick={() => setForm(`edit-${c.id}`)}>Edit</button>
                            <button type="button" className="btn btn-link btn-sm text-danger" disabled={busy}
                              onClick={() => {
                                if (window.confirm(`Delete "${c.title}"?`)) void run(() => acceptanceApi.deleteTestCase(c.id), 'Test case deleted.');
                              }}>Delete</button>
                          </div>
                        )}
                      </div>
                      <CaseText c={c} />
                    </div>
                  ))}
                  {data.canEdit && (form === `new-${r.id}` ? (
                    <CaseForm id={`r${r.id}`} busy={busy} onBack={() => setForm(null)}
                      onSave={(input) => void run(() => acceptanceApi.addTestCase(r.id, input), 'Test case added.')} />
                  ) : (
                    <button type="button" className="btn btn-outline-primary btn-sm mt-2" onClick={() => setForm(`new-${r.id}`)}>Add test case</button>
                  ))}
                </article>
              );
            })}
            {data.canEdit && (
              <form className="tm-card p-3" onSubmit={(e) => void addRequirement(e)}>
                <label htmlFor="new-req" className="form-label">New requirement</label>
                <div className="d-flex gap-2">
                  <input id="new-req" className="form-control" maxLength={300} required value={newRequirement} onChange={(e) => setNewRequirement(e.target.value)} />
                  <button type="submit" className="btn btn-primary" disabled={busy}>Add</button>
                </div>
              </form>
            )}
          </section>

          <section aria-label="Demos">
            <h2 className="h5">Demos</h2>
            {scheduleForm()}
            {data.demos.length === 0 && <p className="text-secondary">No demos yet.</p>}
            {data.demos.map((d) => (
              <article key={d.id} className="tm-card p-3 mb-2">
                <DemoSummary demo={d} />
                {d.markedCases > 0 && (
                  <ul className="list-unstyled mt-2 mb-0">
                    {d.cases.map((c) => (
                      <li key={c.testCaseId} className="border-top py-2">
                        <ResultBadge passed={c.passed} /> R{c.requirementNumber}: {c.title}
                        {c.notes && <div className="small text-secondary" style={{ whiteSpace: 'pre-wrap' }}>{c.notes}</div>}
                      </li>
                    ))}
                  </ul>
                )}
                {d.status === 'COMPLETED' && d.passedCases < d.totalCases && (
                  <Link to="/milestones" className="small">See the tasks for failed cases in Milestones</Link>
                )}
                {d.canCancel && (
                  <button type="button" className="btn btn-outline-danger btn-sm mt-2" disabled={busy}
                    onClick={() => {
                      if (window.confirm('Cancel this demo?')) void run(() => acceptanceApi.cancelDemo(d.id), 'Demo cancelled.');
                    }}>Cancel demo</button>
                )}
              </article>
            ))}
          </section>
        </>
      )}
    </div>
  );
}
