import { PLACEMENT_STATUS_CLASS, Placement } from '../api/placements';
import { ROLE_LABELS } from '../api/supervision';

function day(iso: string) {
  return new Date(iso + 'T00:00:00').toLocaleDateString();
}

/** Shared F21 card body for the student and the Chairperson pages. */
export default function PlacementDetails({ p }: { p: Placement }) {
  return (
    <>
      <div className="d-flex flex-wrap justify-content-between align-items-start gap-2">
        <div>
          <h2 className="h5 mb-1">{p.jobRole} at {p.company.name}</h2>
          <div className="small text-secondary">
            {p.studentName}{p.studentNumber ? ` (${p.studentNumber})` : ''} &middot; {p.semester} &middot;{' '}
            {day(p.startDate)} to {day(p.endDate)}
          </div>
        </div>
        <span className={`badge ${PLACEMENT_STATUS_CLASS[p.status]}`}>{p.status}</span>
      </div>

      <div className="row g-3 mt-1 small">
        <div className="col-md-6">
          <div className="fw-semibold">
            Company {p.company.approved ? '' : <span className="badge text-bg-info ms-1">New proposal</span>}
          </div>
          {p.company.industry && <div>{p.company.industry}</div>}
          {p.company.address && <div className="text-secondary">{p.company.address}</div>}
          {p.company.website && <div className="text-secondary">{p.company.website}</div>}
          {p.company.description && <div className="mt-1">{p.company.description}</div>}
        </div>
        <div className="col-md-6">
          <div className="fw-semibold">Industry supervisor</div>
          <div>{p.industrySupervisorName}{p.industrySupervisorTitle ? `, ${p.industrySupervisorTitle}` : ''}</div>
          <div className="text-secondary">{p.industrySupervisorEmail}</div>
          {p.industrySupervisorPhone && <div className="text-secondary">{p.industrySupervisorPhone}</div>}
        </div>
      </div>

      {p.internalSupervisorName && p.internalRole && (
        <div className="small mt-2">
          Internal {ROLE_LABELS[p.internalRole].toLowerCase()}: <strong>{p.internalSupervisorName}</strong>
        </div>
      )}
      {p.decisionReason && (
        <div className="small mt-1">
          {p.status === 'REJECTED' ? 'Reason' : 'Note'}: {p.decisionReason}
        </div>
      )}

      {p.log.length > 0 && (
        <details className="small mt-2">
          <summary className="text-secondary">Decision log ({p.log.length})</summary>
          <ul className="list-unstyled mt-1 mb-0">
            {p.log.map((l, i) => (
              <li key={i}>
                {new Date(l.at).toLocaleString()} &middot; <strong>{l.action}</strong> by {l.actorName}
                {l.reason ? ` - ${l.reason}` : ''}
              </li>
            ))}
          </ul>
        </details>
      )}
    </>
  );
}
