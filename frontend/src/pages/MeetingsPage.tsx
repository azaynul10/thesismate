import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import { Group, groupsApi } from '../api/groups';
import { GroupMeetings, Meeting, meetingsApi } from '../api/meetings';
import MeetingDetails, { Place, slotTime } from '../components/MeetingDetails';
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

export default function MeetingsPage({ user, authChecked }: Props) {
  const isStudent = user?.role === 'STUDENT';
  const [group, setGroup] = useState<Group | null>(null);
  const [data, setData] = useState<GroupMeetings | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const [slotId, setSlotId] = useState('');
  const [agenda, setAgenda] = useState('');
  // the meeting being changed, and how
  const [change, setChange] = useState<{ id: number; kind: 'move' | 'cancel' } | null>(null);
  const [newSlotId, setNewSlotId] = useState('');
  const [reason, setReason] = useState('');

  const load = useCallback(async () => {
    try {
      const g = await groupsApi.myGroup();
      setGroup(g);
      setData(await meetingsApi.ofGroup(g.id));
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) setGroup(null);
      else setError(messageOf(e));
    } finally {
      setLoading(false);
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
      setChange(null);
      setSlotId('');
      setAgenda('');
    } catch (e) {
      setError(messageOf(e));
    } finally {
      // also after an error: the slot may have been taken by another group
      await load();
      setBusy(false);
    }
  }

  function startChange(id: number, kind: 'move' | 'cancel') {
    setChange({ id, kind });
    setNewSlotId('');
    setReason('');
  }

  function book(e: FormEvent) {
    e.preventDefault();
    if (!group || !slotId) return;
    void run(() => meetingsApi.book(group.id, Number(slotId), agenda), 'Meeting booked. Your supervisor has been told.');
  }

  if (!authChecked) return <p className="text-secondary">Loading...</p>;
  if (!user) return <Navigate to="/login" replace />;
  if (user.role === 'SUPERVISOR') return <Navigate to="/supervisor/meetings" replace />;
  if (!isStudent) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Meetings</h1>
        <p className="text-secondary mb-0">Meetings are booked by student groups with their supervisors.</p>
      </div>
    );
  }
  if (loading) return <p className="text-secondary">Loading...</p>;
  if (!group || !data) {
    return (
      <div className="tm-card p-4">
        <h1 className="h4 mb-2">Meetings</h1>
        {error ? (
          <p className="mb-0">{error}</p>
        ) : (
          <p className="mb-0">
            You need a group before you can book meetings. <Link to="/groups">Go to My Group</Link>.
          </p>
        )}
      </div>
    );
  }

  const { openSlots, noticeHours } = data;
  const booked = data.meetings.filter((m) => m.status === 'BOOKED').reverse();
  const history = data.meetings.filter((m) => m.status !== 'BOOKED');

  function changeForm(m: Meeting) {
    if (change?.id !== m.id) return null;
    if (change.kind === 'cancel') {
      return (
        <form
          className="mt-3"
          onSubmit={(e) => {
            e.preventDefault();
            void run(() => meetingsApi.cancel(m.id, reason), 'Meeting cancelled.');
          }}
        >
          <label htmlFor={`cancel-${m.id}`} className="form-label">Why are you cancelling?</label>
          <input id={`cancel-${m.id}`} className="form-control mb-2" value={reason} maxLength={500} required
            onChange={(e) => setReason(e.target.value)} />
          <button type="submit" className="btn btn-danger btn-sm me-2" disabled={busy}>Cancel meeting</button>
          <button type="button" className="btn btn-outline-secondary btn-sm" onClick={() => setChange(null)}>Keep it</button>
        </form>
      );
    }
    const options = openSlots.filter((s) => s.supervisorId === m.supervisorId);
    if (options.length === 0) {
      return <p className="mt-3 mb-0 text-secondary">{m.supervisorName} has no other free slots right now.</p>;
    }
    return (
      <form
        className="mt-3"
        onSubmit={(e) => {
          e.preventDefault();
          void run(() => meetingsApi.reschedule(m.id, Number(newSlotId)), 'Meeting moved.');
        }}
      >
        <label htmlFor={`move-${m.id}`} className="form-label">New time</label>
        <select id={`move-${m.id}`} className="form-select mb-2" value={newSlotId} required
          onChange={(e) => setNewSlotId(e.target.value)}>
          <option value="">Choose a free slot</option>
          {options.map((s) => (
            <option key={s.id} value={s.id}>{slotTime(s.startsAt, s.endsAt)}</option>
          ))}
        </select>
        <button type="submit" className="btn btn-primary btn-sm me-2" disabled={busy}>Move meeting</button>
        <button type="button" className="btn btn-outline-secondary btn-sm" onClick={() => setChange(null)}>Keep the old time</button>
      </form>
    );
  }

  return (
    <div>
      <h1 className="h3 mb-3">Meetings</h1>

      <div aria-live="polite">
        {error && <div className="alert alert-danger" role="alert">{error}</div>}
        {notice && <div className="alert alert-success" role="status">{notice}</div>}
      </div>
      {data.notice && <div className="alert alert-secondary">{data.notice}</div>}

      {data.canBook && (
        <form className="tm-card p-3 mb-4" onSubmit={book}>
          <h2 className="h5 mb-3">Book a meeting</h2>
          {openSlots.length === 0 ? (
            <p className="text-secondary mb-0">Your supervisors have no free slots right now. Check again later.</p>
          ) : (
            <>
              <fieldset className="mb-3">
                <legend className="form-label fs-6">Free slots</legend>
                {openSlots.map((s) => (
                  <div key={s.id} className="form-check">
                    <input type="radio" name="slot" className="form-check-input" id={`slot-${s.id}`} value={s.id} required
                      checked={slotId === String(s.id)} onChange={(e) => setSlotId(e.target.value)} />
                    <label className="form-check-label" htmlFor={`slot-${s.id}`}>
                      {slotTime(s.startsAt, s.endsAt)}
                      <span className="text-secondary"> with {s.supervisorName} · <Place location={s.location} /></span>
                    </label>
                  </div>
                ))}
              </fieldset>
              <div className="mb-3">
                <label htmlFor="mt-agenda" className="form-label">What do you want to discuss?</label>
                <textarea id="mt-agenda" className="form-control" rows={3} maxLength={2000} value={agenda} required
                  onChange={(e) => setAgenda(e.target.value)} />
              </div>
              <button type="submit" className="btn btn-primary" disabled={busy}>Book meeting</button>
              <p className="small text-secondary mt-2 mb-0">
                You can move or cancel a meeting until {noticeHours} hours before it starts.
              </p>
            </>
          )}
        </form>
      )}

      <section aria-label="Booked meetings" className="mb-4">
        <h2 className="h5">Booked meetings</h2>
        {booked.length === 0 && <p className="text-secondary">No booked meetings.</p>}
        {booked.map((m) => (
          <article key={m.id} className="tm-card p-3 mb-2">
            <MeetingDetails meeting={m} title={`With ${m.supervisorName}`} />
            {m.canChange ? (
              change?.id !== m.id && (
                <div className="mt-2">
                  <button type="button" className="btn btn-outline-primary btn-sm me-2" onClick={() => startChange(m.id, 'move')}>Move</button>
                  <button type="button" className="btn btn-outline-danger btn-sm" onClick={() => startChange(m.id, 'cancel')}>Cancel</button>
                </div>
              )
            ) : (
              <p className="small text-secondary mb-0">
                {m.minutesDue
                  ? 'Waiting for your supervisor to record the minutes.'
                  : `Starts in less than ${noticeHours} hours, so it can no longer be moved or cancelled.`}
              </p>
            )}
            {changeForm(m)}
          </article>
        ))}
      </section>

      <section aria-label="Meeting history">
        <h2 className="h5">History</h2>
        {history.length === 0 && <p className="text-secondary">No past meetings yet.</p>}
        {history.map((m) => (
          <article key={m.id} className="tm-card p-3 mb-2">
            <MeetingDetails meeting={m} title={`With ${m.supervisorName}`} />
            {m.actions.length > 0 && <Link to="/milestones" className="small">See the follow-up tasks in Milestones</Link>}
          </article>
        ))}
      </section>
    </div>
  );
}
