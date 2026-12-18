import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { Group, groupsApi } from '../api/groups';
import {
  CRITERIA,
  CriterionKey,
  PeerEvaluationView,
  RoundView,
  SCORE_LABELS,
  peerEvaluationApi,
} from '../api/peerEvaluation';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

type Draft = Partial<Record<CriterionKey, number>>;

function messageOf(e: unknown): string {
  if (e instanceof ApiError) {
    const details = Object.values(e.fieldErrors);
    return details.length > 0 ? `${e.message}: ${details.join(', ')}` : e.message;
  }
  return 'Something went wrong. Please try again.';
}

function day(value: string | null): string {
  if (!value) return 'no due date';
  return new Date(`${value}T00:00:00`).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });
}

// F9: a member rates each teammate once per milestone. Ratings are private and cannot be changed afterwards.
export default function PeerEvaluationPage({ user, authChecked }: Props) {
  const isStudent = user?.role === 'STUDENT';
  const [group, setGroup] = useState<Group | null>(null);
  const [view, setView] = useState<PeerEvaluationView | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [openMilestone, setOpenMilestone] = useState<number | null>(null);
  // draft scores keyed by "milestoneId:rateeId"
  const [drafts, setDrafts] = useState<Record<string, Draft>>({});

  const load = useCallback(async () => {
    try {
      const g = await groupsApi.myGroup();
      setGroup(g);
      setView(await peerEvaluationApi.mine(g.id));
      setError(null);
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) {
        setGroup(null);
      } else {
        setError(messageOf(e));
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (isStudent) void load();
  }, [isStudent, load]);

  function setScore(milestoneId: number, rateeId: number, key: CriterionKey, value: number) {
    const k = `${milestoneId}:${rateeId}`;
    setDrafts((d) => ({ ...d, [k]: { ...d[k], [key]: value } }));
  }

  function draftOf(milestoneId: number, rateeId: number): Draft {
    return drafts[`${milestoneId}:${rateeId}`] ?? {};
  }

  async function handleSubmit(e: FormEvent, round: RoundView) {
    e.preventDefault();
    setError(null);
    setNotice(null);
    const pending = round.teammates.filter((t) => !t.rated);
    const ratings = [];
    for (const t of pending) {
      const d = draftOf(round.milestoneId, t.userId);
      if (CRITERIA.some((c) => d[c.key] === undefined)) {
        setError(`Score every criterion for ${t.fullName}`);
        return;
      }
      ratings.push({
        rateeId: t.userId,
        contribution: d.contribution as number,
        reliability: d.reliability as number,
        communication: d.communication as number,
        quality: d.quality as number,
      });
    }
    if (ratings.length === 0) return;
    setBusy(true);
    try {
      await peerEvaluationApi.submit(round.milestoneId, ratings);
      setNotice(`Your ratings for "${round.title}" were saved. They stay private and cannot be changed.`);
      setOpenMilestone(null);
      if (group) setView(await peerEvaluationApi.mine(group.id));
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
        <h1 className="h4 mb-2">Peer ratings</h1>
        <p className="text-secondary mb-0">
          Group members rate each other here. Supervisors see the combined results on the Peer Ratings page.
        </p>
      </div>
    );
  }
  if (loading) return <p className="text-secondary">Loading...</p>;
  if (!group || !view) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Peer ratings</h1>
        <p className="text-secondary mb-0">
          You need a group first. <Link to="/groups">Go to My Group</Link>.
        </p>
      </div>
    );
  }

  return (
    <div className="d-flex flex-column gap-3">
      <div>
        <h1 className="h3 mb-1">Peer ratings</h1>
        <p className="text-secondary mb-0">
          Rate each teammate on four criteria, once per milestone. Your ratings are private: teammates never see
          them and supervisors only see combined results. You cannot rate yourself and a saved rating cannot be changed.
        </p>
      </div>

      {error && <div className="alert alert-danger mb-0">{error}</div>}
      {notice && <div className="alert alert-success mb-0">{notice}</div>}

      {!view.enabled && (
        <div className="alert alert-info mb-0">Peer ratings are only used in groups of two or more members.</div>
      )}
      {view.enabled && view.rounds.length === 0 && (
        <div className="tm-card p-4 text-secondary">
          Your group has no milestones yet. Plan them on <Link to="/milestones">Milestones</Link>.
        </div>
      )}

      {view.rounds.map((round) => {
        const expanded = openMilestone === round.milestoneId;
        return (
          <article key={round.milestoneId} className="tm-card p-3">
            <div className="d-flex flex-wrap justify-content-between gap-2">
              <div>
                <h2 className="h5 mb-1">{round.title}</h2>
                <div className="small text-secondary">Due {day(round.dueDate)}</div>
              </div>
              <div>
                {round.completed && <span className="badge text-bg-success me-1">Completed</span>}
                {round.open
                  ? <span className="badge text-bg-primary">Open for ratings</span>
                  : <span className="badge text-bg-secondary">Not open yet</span>}
              </div>
            </div>

            <ul className="list-unstyled small mt-2 mb-0">
              {round.teammates.map((t) => (
                <li key={t.userId}>
                  {t.fullName}{t.studentId ? ` (${t.studentId})` : ''}{' '}
                  {t.rated
                    ? <span className="badge text-bg-success">Rated</span>
                    : <span className="badge text-bg-light border">Not rated</span>}
                </li>
              ))}
            </ul>
            {round.note && <div className="small text-secondary mt-2">{round.note}</div>}

            {round.canRate && !expanded && (
              <button type="button" className="btn btn-primary btn-sm mt-3"
                      onClick={() => setOpenMilestone(round.milestoneId)}>
                Rate teammates
              </button>
            )}

            {round.canRate && expanded && (
              <form className="mt-3" onSubmit={(e) => void handleSubmit(e, round)}>
                {round.teammates.filter((t) => !t.rated).map((t) => (
                  <fieldset key={t.userId} className="border rounded p-3 mb-3">
                    <legend className="float-none w-auto px-2 h6 mb-2">{t.fullName}</legend>
                    <div className="row g-3">
                      {CRITERIA.map((c) => {
                        const id = `r-${round.milestoneId}-${t.userId}-${c.key}`;
                        return (
                          <div className="col-md-6" key={c.key}>
                            <label htmlFor={id} className="form-label small mb-1">
                              {c.label} <span className="text-secondary">({c.hint})</span>
                            </label>
                            <select id={id} className="form-select form-select-sm"
                                    value={draftOf(round.milestoneId, t.userId)[c.key] ?? ''}
                                    onChange={(e) => setScore(round.milestoneId, t.userId, c.key, Number(e.target.value))}
                                    required>
                              <option value="" disabled>Choose a score</option>
                              {[5, 4, 3, 2, 1].map((n) => (
                                <option key={n} value={n}>{SCORE_LABELS[n]}</option>
                              ))}
                            </select>
                          </div>
                        );
                      })}
                    </div>
                  </fieldset>
                ))}
                <div className="d-flex gap-2">
                  <button type="submit" className="btn btn-primary btn-sm" disabled={busy}>
                    Save ratings
                  </button>
                  <button type="button" className="btn btn-outline-secondary btn-sm" disabled={busy}
                          onClick={() => setOpenMilestone(null)}>
                    Cancel
                  </button>
                </div>
                <div className="small text-secondary mt-2">Saved ratings are final.</div>
              </form>
            )}
          </article>
        );
      })}
    </div>
  );
}
