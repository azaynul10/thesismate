import { useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { GroupEvaluation, evaluationsApi } from '../api/evaluations';
import { groupsApi } from '../api/groups';
import EvaluationResult, { phaseTitle } from '../components/EvaluationResult';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

export default function GroupEvaluationPage({ user, authChecked }: Props) {
  const isStudent = user?.role === 'STUDENT';
  const [list, setList] = useState<GroupEvaluation[] | null>(null);
  const [noGroup, setNoGroup] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!isStudent) return;
    groupsApi
      .myGroup()
      .then((g) => evaluationsApi.ofGroup(g.id))
      .then(setList)
      .catch((e: unknown) => {
        if (e instanceof ApiError && e.status === 404) setNoGroup(true);
        else setError(e instanceof ApiError ? e.message : 'Something went wrong. Please try again.');
      });
  }, [isStudent]);

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isStudent) return <Navigate to="/evaluations" replace />;

  return (
    <div>
      <h1 className="h3 mb-3">Evaluation results</h1>
      <p className="text-secondary">
        Pre-Thesis 1 and 2 need at least 60% and a convinced panel. Results appear once every evaluator has submitted.
      </p>
      {error && <div className="alert alert-danger" role="alert">{error}</div>}
      {noGroup && <p>You need a group first. <Link to="/groups">Go to My Group</Link>.</p>}
      {!list && !error && !noGroup && <p className="text-secondary">Loading...</p>}
      {list?.length === 0 && <p className="text-secondary">Your group has not been given an evaluation panel yet.</p>}
      {list?.map((g) => (
        <article key={g.panelId} className="tm-card p-3 mb-2">
          <h2 className="h5">{phaseTitle(g.phase, g.attempt)}</h2>
          {g.result ? <EvaluationResult result={g.result} /> : (
            <p className="text-secondary mb-0">{g.submittedCount} of {g.evaluatorCount} evaluators have submitted.</p>
          )}
        </article>
      ))}
    </div>
  );
}
