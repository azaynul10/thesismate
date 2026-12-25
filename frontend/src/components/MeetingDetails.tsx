import { Meeting } from '../api/meetings';

const STATUS_BADGE: Record<Meeting['status'], string> = {
  BOOKED: 'text-bg-primary',
  CANCELLED: 'text-bg-secondary',
  COMPLETED: 'text-bg-success',
};

const STATUS_LABEL: Record<Meeting['status'], string> = {
  BOOKED: 'Booked',
  CANCELLED: 'Cancelled',
  COMPLETED: 'Minutes recorded',
};

export function slotTime(startsAt: string, endsAt: string): string {
  const start = new Date(startsAt);
  const date = start.toLocaleDateString(undefined, { weekday: 'short', day: 'numeric', month: 'short', year: 'numeric' });
  const time = (d: Date) => d.toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' });
  return `${date}, ${time(start)} to ${time(new Date(endsAt))}`;
}

/** A room name, or a clickable link when the location is a web address. */
export function Place({ location }: { location: string }) {
  if (/^https?:\/\//i.test(location)) {
    return (
      <a href={location} target="_blank" rel="noreferrer">
        Online meeting link
      </a>
    );
  }
  return <>{location}</>;
}

/** What both sides see of one meeting: time, agenda, and the minutes or the reason it was cancelled. */
export default function MeetingDetails({ meeting: m, title }: { meeting: Meeting; title: string }) {
  return (
    <>
      <div className="d-flex flex-wrap justify-content-between align-items-start gap-2 mb-2">
        <div>
          <strong>{title}</strong>
          <div className="small text-secondary">
            {slotTime(m.startsAt, m.endsAt)} · <Place location={m.location} />
          </div>
        </div>
        <span className={`badge ${STATUS_BADGE[m.status]}`}>{STATUS_LABEL[m.status]}</span>
      </div>
      <p className="mb-1" style={{ whiteSpace: 'pre-wrap' }}>
        <strong>Agenda:</strong> {m.agenda}
      </p>
      <p className="small text-secondary mb-1">Booked by {m.bookedByName}</p>
      {m.status === 'CANCELLED' && (
        <p className="mb-1" style={{ whiteSpace: 'pre-wrap' }}>
          <strong>Cancelled by {m.cancelledByName}:</strong> {m.cancelReason}
        </p>
      )}
      {m.minutes && (
        <div className="border-top pt-2 mt-2">
          <p className="mb-1" style={{ whiteSpace: 'pre-wrap' }}>
            <strong>Minutes:</strong> {m.minutes}
          </p>
          {m.actions.length > 0 && (
            <>
              <strong>Follow-up actions</strong>
              <ul className="mb-1">
                {m.actions.map((a) => (
                  <li key={a.id}>
                    {a.description}
                    <span className="text-secondary">
                      {a.assigneeName ? `, ${a.assigneeName}` : ''}
                      {a.dueDate ? `, due ${new Date(`${a.dueDate}T00:00:00`).toLocaleDateString()}` : ''}
                    </span>
                  </li>
                ))}
              </ul>
            </>
          )}
        </div>
      )}
    </>
  );
}
