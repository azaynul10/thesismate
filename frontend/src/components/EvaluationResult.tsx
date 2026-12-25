import { TRACK_LABELS } from '../api/groups';
import { EvaluatedGroup, EvaluationResult as Result, Outcome, PHASE_NAMES, Phase } from '../api/evaluations';

const OUTCOME: Record<Outcome, { label: string; badge: string }> = {
  PROMOTED: { label: 'Promoted', badge: 'text-bg-success' },
  COMPLETED: { label: 'Completed', badge: 'text-bg-success' },
  NOT_PROMOTED: { label: 'Not promoted', badge: 'text-bg-danger' },
  INCOMPLETE: { label: 'Incomplete', badge: 'text-bg-warning' },
};

export function groupTitle(g: EvaluatedGroup): string {
  return `${TRACK_LABELS[g.track]} group ${g.id}: ${g.memberNames.join(', ')}`;
}

export function phaseTitle(phase: Phase, attempt: number): string {
  return attempt > 1 ? `${PHASE_NAMES[phase]}, attempt ${attempt}` : PHASE_NAMES[phase];
}

export function OutcomeBadge({ outcome }: { outcome: Outcome }) {
  return <span className={`badge ${OUTCOME[outcome].badge}`}>{OUTCOME[outcome].label}</span>;
}

/** The released result of a panel: average, points per criterion and the evaluators' comments. */
export default function EvaluationResult({ result }: { result: Result }) {
  return (
    <div>
      <p className="mb-2">
        <OutcomeBadge outcome={result.outcome} /> <strong className="ms-1">{result.averagePercent}%</strong>
        <span className="small text-secondary"> released {new Date(result.releasedAt).toLocaleString()}</span>
      </p>
      <table className="table table-sm mb-2">
        <thead>
          <tr>
            <th scope="col">Criterion</th>
            <th scope="col" className="text-end">Average points</th>
          </tr>
        </thead>
        <tbody>
          {result.criteria.map((c) => (
            <tr key={c.key}>
              <td>{c.label}</td>
              <td className="text-end">{c.averagePoints} / {c.maxPoints}</td>
            </tr>
          ))}
        </tbody>
      </table>
      {result.comments.length > 0 && (
        <>
          <strong>Comments from the panel</strong>
          <ul className="mb-0">
            {result.comments.map((c, i) => <li key={i} style={{ whiteSpace: 'pre-wrap' }}>{c}</li>)}
          </ul>
        </>
      )}
    </div>
  );
}
