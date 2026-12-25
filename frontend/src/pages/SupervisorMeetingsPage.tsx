import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { TRACK_LABELS } from '../api/groups';
import { ActionInput, Meeting, MeetingSlot, SupervisorMeetings, meetingsApi } from '../api/meetings';
import MeetingDetails, { Place, slotTime } from '../components/MeetingDetails';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

const LENGTHS = [15, 20, 30, 45, 60, 90, 120];

function messageOf(e: unknown): string {
  if (e instanceof ApiError) {
    const details = Object.values(e.fieldErrors);
    return details.length > 0 ? `${e.message}: ${details.join(', ')}` : e.message;
  }
  return 'Something went wrong. Please try again.';
}

function titleOf(m: Meeting): string {
  return `${TRACK_LABELS[m.track]} group: ${m.members.map((p) => p.fullName).join(', ')}`;
}

function MinutesForm({ meeting, busy, onSave }: {
  meeting: Meeting;
  busy: boolean;
  onSave: (minutes: string, actions: ActionInput[]) => void;
}) {
  const [minutes, setMinutes] = useState('');
  const [actions, setActions] = useState<ActionInput[]>([]);
  const update = (i: number, part: Partial<ActionInput>) =>
    setActions((list) => list.map((a, n) => (n === i ? { ...a, ...part } : a)));

  return (
    <form
      className="border-top pt-3 mt-2"
      onSubmit={(e) => {
        e.preventDefault();
        onSave(minutes, actions);
      }}
    >
      <label htmlFor={`minutes-${meeting.id}`} className="form-label">Minutes</label>
      <textarea id={`minutes-${meeting.id}`} className="form-control mb-3" rows={4} maxLength={10000} required
        value={minutes} onChange={(e) => setMinutes(e.target.value)} />
      {actions.map((a, i) => (
        <fieldset key={i} className="row g-2 align-items-end mb-2">
          <legend className="visually-hidden">Follow-up action {i + 1}</legend>
          <div className="col-md-5">
            <label htmlFor={`act-${meeting.id}-${i}`} className="form-label small mb-1">Follow-up action</label>
            <input id={`act-${meeting.id}-${i}`} className="form-control" maxLength={200} required value={a.description}
              onChange={(e) => update(i, { description: e.target.value })} />
          </div>
          <div className="col-md-3">
            <label htmlFor={`who-${meeting.id}-${i}`} className="form-label small mb-1">Assigned to</label>
            <select id={`who-${meeting.id}-${i}`} className="form-select" value={a.assigneeId ?? ''}
              onChange={(e) => update(i, { assigneeId: e.target.value ? Number(e.target.value) : null })}>
              <option value="">Whole group</option>
              {meeting.members.map((p) => <option key={p.id} value={p.id}>{p.fullName}</option>)}
            </select>
          </div>
          <div className="col-md-3">
            <label htmlFor={`due-${meeting.id}-${i}`} className="form-label small mb-1">Due</label>
            <input id={`due-${meeting.id}-${i}`} type="date" className="form-control" min={meeting.startsAt.slice(0, 10)}
              value={a.dueDate ?? ''} onChange={(e) => update(i, { dueDate: e.target.value || null })} />
          </div>
          <div className="col-md-1">
            <button type="button" className="btn btn-outline-secondary" aria-label={`Remove action ${i + 1}`}
              onClick={() => setActions((list) => list.filter((_, n) => n !== i))}>×</button>
          </div>
        </fieldset>
      ))}
      <button type="button" className="btn btn-outline-primary btn-sm me-2" disabled={actions.length >= 20}
        onClick={() => setActions((list) => [...list, { description: '', assigneeId: null, dueDate: null }])}>
        Add follow-up action
      </button>
      <button type="submit" className="btn btn-primary btn-sm" disabled={busy}>Save minutes</button>
      <p className="small text-secondary mt-2 mb-0">
        Minutes cannot be changed after saving. Each action becomes a task in the group's milestones.
      </p>
    </form>
  );
}

export default function SupervisorMeetingsPage({ user, authChecked }: Props) {
  const isSupervisor = user?.role === 'SUPERVISOR';
  const [data, setData] = useState<SupervisorMeetings | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [startsAt, setStartsAt] = useState('');
  const [length, setLength] = useState(30);
  const [location, setLocation] = useState('');
  const [cancelling, setCancelling] = useState<number | null>(null);
  const [reason, setReason] = useState('');

  const load = useCallback(async () => {
    try {
      setData(await meetingsApi.mySlots());
    } catch (e) {
      setError(messageOf(e));
    }
  }, []);

  useEffect(() => {
    if (isSupervisor) void load();
  }, [isSupervisor, load]);

  async function run(action: () => Promise<unknown>, success: string): Promise<boolean> {
    setBusy(true);
    setError(null);
    setNotice(null);
    try {
      await action();
      setNotice(success);
      return true;
    } catch (e) {
      setError(messageOf(e));
      return false;
    } finally {
      await load();
      setBusy(false);
    }
  }

  async function publish(e: FormEvent) {
    e.preventDefault();
    if (await run(() => meetingsApi.publish(startsAt, length, location), 'Slot published.')) setStartsAt('');
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (!isSupervisor) return <Navigate to="/meetings" replace />;

  const slots = data?.slots ?? [];
  const now = Date.now();
  const due = slots.filter((s) => s.meeting?.minutesDue);
  const upcoming = slots.filter((s) => new Date(s.startsAt).getTime() > now);
  const done = slots.filter((s) => s.meeting?.status === 'COMPLETED').reverse();

  function upcomingCard(s: MeetingSlot) {
    const m = s.meeting;
    if (!m) {
      return (
        <article key={s.id} className="tm-card p-3 mb-2 d-flex flex-wrap justify-content-between align-items-center gap-2">
          <div>
            <strong>{slotTime(s.startsAt, s.endsAt)}</strong>
            <div className="small text-secondary"><Place location={s.location} /></div>
          </div>
          <div className="d-flex align-items-center gap-2">
            <span className="badge text-bg-light border text-dark">Free</span>
            <button type="button" className="btn btn-outline-secondary btn-sm" disabled={busy}
              onClick={() => void run(() => meetingsApi.withdraw(s.id), 'Slot withdrawn.')}>Withdraw</button>
          </div>
        </article>
      );
    }
    return (
      <article key={s.id} className="tm-card p-3 mb-2">
        <MeetingDetails meeting={m} title={titleOf(m)} />
        {!m.canChange && (
          <p className="small text-secondary mb-0">
            Starts in less than {data?.noticeHours} hours, so it can no longer be cancelled.
          </p>
        )}
        {m.canChange && cancelling !== m.id && (
          <button type="button" className="btn btn-outline-danger btn-sm"
            onClick={() => { setCancelling(m.id); setReason(''); }}>Cancel meeting</button>
        )}
        {m.canChange && cancelling === m.id && (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              void run(() => meetingsApi.cancel(m.id, reason), 'Meeting cancelled and slot withdrawn.');
            }}
          >
            <label htmlFor={`sc-${m.id}`} className="form-label">Reason for the group</label>
            <input id={`sc-${m.id}`} className="form-control mb-2" maxLength={500} required value={reason}
              onChange={(e) => setReason(e.target.value)} />
            <button type="submit" className="btn btn-danger btn-sm me-2" disabled={busy}>Cancel meeting</button>
            <button type="button" className="btn btn-outline-secondary btn-sm" onClick={() => setCancelling(null)}>Keep it</button>
          </form>
        )}
      </article>
    );
  }

  return (
    <div>
      <h1 className="h3 mb-3">Meetings</h1>
      <div aria-live="polite">
        {error && <div className="alert alert-danger" role="alert">{error}</div>}
        {notice && <div className="alert alert-success" role="status">{notice}</div>}
      </div>

      <form className="tm-card p-3 mb-4" onSubmit={(e) => void publish(e)}>
        <h2 className="h5 mb-3">Publish a slot</h2>
        <div className="row g-3 align-items-end">
          <div className="col-md-4">
            <label htmlFor="ms-start" className="form-label">Starts</label>
            <input id="ms-start" type="datetime-local" className="form-control" value={startsAt} required
              onChange={(e) => setStartsAt(e.target.value)} />
          </div>
          <div className="col-md-2">
            <label htmlFor="ms-length" className="form-label">Length</label>
            <select id="ms-length" className="form-select" value={length} onChange={(e) => setLength(Number(e.target.value))}>
              {LENGTHS.map((n) => <option key={n} value={n}>{n} min</option>)}
            </select>
          </div>
          <div className="col-md-4">
            <label htmlFor="ms-place" className="form-label">Room or meeting link</label>
            <input id="ms-place" className="form-control" value={location} maxLength={300} required
              onChange={(e) => setLocation(e.target.value)} />
          </div>
          <div className="col-md-2">
            <button type="submit" className="btn btn-primary w-100" disabled={busy}>Publish</button>
          </div>
        </div>
      </form>

      {!data && !error && <p className="text-secondary">Loading...</p>}

      {due.length > 0 && (
        <section aria-label="Minutes to record" className="mb-4">
          <h2 className="h5">Minutes to record</h2>
          {due.map((s) => s.meeting && (
            <article key={s.id} className="tm-card p-3 mb-2">
              <MeetingDetails meeting={s.meeting} title={titleOf(s.meeting)} />
              <MinutesForm meeting={s.meeting} busy={busy}
                onSave={(minutes, actions) =>
                  void run(() => meetingsApi.recordMinutes(s.meeting!.id, minutes, actions), 'Minutes saved.')} />
            </article>
          ))}
        </section>
      )}

      {data && (
        <section aria-label="Upcoming slots" className="mb-4">
          <h2 className="h5">Upcoming slots</h2>
          {upcoming.length === 0 && <p className="text-secondary">No upcoming slots. Publish one so your groups can book.</p>}
          {upcoming.map(upcomingCard)}
        </section>
      )}

      {done.length > 0 && (
        <section aria-label="Past meetings">
          <h2 className="h5">Past meetings</h2>
          {done.map((s) => s.meeting && (
            <article key={s.id} className="tm-card p-3 mb-2">
              <MeetingDetails meeting={s.meeting} title={titleOf(s.meeting)} />
            </article>
          ))}
        </section>
      )}
    </div>
  );
}
