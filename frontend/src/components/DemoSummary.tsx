import { Demo, DemoCase } from '../api/acceptance';
import { PHASE_NAMES } from '../api/evaluations';
import { Place } from './MeetingDetails';

const STATUS: Record<Demo['status'], { label: string; badge: string }> = {
  SCHEDULED: { label: 'Scheduled', badge: 'text-bg-primary' },
  COMPLETED: { label: 'Completed', badge: 'text-bg-success' },
  CANCELLED: { label: 'Cancelled', badge: 'text-bg-secondary' },
};

export function ResultBadge({ passed }: { passed: boolean | null }) {
  if (passed === null) return <span className="badge text-bg-light border text-dark">Not marked</span>;
  return <span className={`badge ${passed ? 'text-bg-success' : 'text-bg-danger'}`}>{passed ? 'Pass' : 'Fail'}</span>;
}

/** The heading of a demo: phase, time, release and, once completed, the pass rate. */
export default function DemoSummary({ demo: d }: { demo: Demo }) {
  return (
    <>
      <div className="d-flex flex-wrap justify-content-between align-items-start gap-2">
        <div>
          <strong>{PHASE_NAMES[d.phase]} demo</strong>
          <div className="small text-secondary">
            {new Date(d.scheduledAt).toLocaleString()} · <Place location={d.location} />
          </div>
          <div className="small text-secondary">
            Release {d.releaseTag}: {d.releaseTitle} ·{' '}
            <a href={d.releaseVideoUrl} target="_blank" rel="noreferrer">Demo video</a>
          </div>
        </div>
        <span className={`badge ${STATUS[d.status].badge}`}>{STATUS[d.status].label}</span>
      </div>
      {d.passRate !== null && (
        <p className="mt-2 mb-0">
          Pass rate: <strong>{d.passRate}%</strong> ({d.passedCases} of {d.totalCases} test cases)
        </p>
      )}
    </>
  );
}

export function CaseText({ c }: { c: Pick<DemoCase, 'steps' | 'expectedResult'> }) {
  return (
    <div className="small" style={{ whiteSpace: 'pre-wrap' }}>
      <div><strong>Steps:</strong> {c.steps}</div>
      <div><strong>Expected:</strong> {c.expectedResult}</div>
    </div>
  );
}
