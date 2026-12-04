import { useCallback, useEffect, useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { ApiError } from '../api/client';
import {
  NotificationItem,
  NotificationPreference,
  announceNotificationChange,
  notificationsApi,
} from '../api/notifications';
import { AuthUser } from './LoginPage';

interface Props {
  user: AuthUser | null;
  authChecked: boolean;
}

function messageOf(e: unknown): string {
  return e instanceof ApiError ? e.message : 'Something went wrong. Please try again.';
}

export default function NotificationsPage({ user, authChecked }: Props) {
  const navigate = useNavigate();
  const [items, setItems] = useState<NotificationItem[]>([]);
  const [prefs, setPrefs] = useState<NotificationPreference[]>([]);
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const signedIn = user !== null;

  const load = useCallback(async () => {
    try {
      const [list, preferences] = await Promise.all([
        notificationsApi.list(unreadOnly, 50),
        notificationsApi.preferences(),
      ]);
      setItems(list);
      setPrefs(preferences);
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setLoading(false);
    }
  }, [unreadOnly]);

  useEffect(() => {
    if (signedIn) {
      void load();
    }
  }, [signedIn, load]);

  async function open(n: NotificationItem) {
    setError(null);
    try {
      if (!n.read) {
        await notificationsApi.markRead(n.id);
        announceNotificationChange();
      }
      if (n.link) {
        navigate(n.link);
      } else {
        await load();
      }
    } catch (e) {
      setError(messageOf(e));
    }
  }

  async function markAll() {
    setBusy(true);
    setError(null);
    try {
      await notificationsApi.markAllRead();
      announceNotificationChange();
      await load();
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setBusy(false);
    }
  }

  async function toggle(p: NotificationPreference) {
    setBusy(true);
    setError(null);
    try {
      const saved = await notificationsApi.updatePreference(p.type, !p.enabled);
      setPrefs((current) => current.map((x) => (x.type === saved.type ? saved : x)));
    } catch (e) {
      setError(messageOf(e));
    } finally {
      setBusy(false);
    }
  }

  if (!authChecked) {
    return <p className="text-secondary">Loading...</p>;
  }
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  if (loading) {
    return <p className="text-secondary">Loading...</p>;
  }

  const unreadCount = items.filter((n) => !n.read).length;

  return (
    <div>
      <h1 className="h3 mb-3">Notifications</h1>

      <div aria-live="polite">
        {error && (
          <div className="alert alert-danger" role="alert">
            {error}
          </div>
        )}
      </div>

      <div className="tm-card p-4 mb-4">
        <div className="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
          <div className="btn-group btn-group-sm" role="group" aria-label="Filter notifications">
            <button
              type="button"
              className={`btn ${unreadOnly ? 'btn-outline-primary' : 'btn-primary'}`}
              onClick={() => setUnreadOnly(false)}
            >
              All
            </button>
            <button
              type="button"
              className={`btn ${unreadOnly ? 'btn-primary' : 'btn-outline-primary'}`}
              onClick={() => setUnreadOnly(true)}
            >
              Unread
            </button>
          </div>
          <button
            type="button"
            className="btn btn-outline-secondary btn-sm"
            disabled={busy || unreadCount === 0}
            onClick={() => void markAll()}
          >
            Mark all as read
          </button>
        </div>

        {items.length === 0 ? (
          <p className="text-secondary mb-0">
            {unreadOnly ? 'You have no unread notifications.' : 'You have no notifications yet.'}
          </p>
        ) : (
          <div className="list-group list-group-flush">
            {items.map((n) => (
              <button
                key={n.id}
                type="button"
                className="list-group-item list-group-item-action px-0 text-start"
                onClick={() => void open(n)}
              >
                <div className="d-flex flex-wrap justify-content-between align-items-start gap-2">
                  <span className={n.read ? '' : 'fw-semibold'}>
                    {!n.read && <span className="badge text-bg-primary me-2">New</span>}
                    {n.title}
                  </span>
                  <span className="small text-secondary">{new Date(n.createdAt).toLocaleString()}</span>
                </div>
                <div className="small mt-1">{n.message}</div>
                <div className="small text-secondary mt-1">{n.typeLabel}</div>
              </button>
            ))}
          </div>
        )}
      </div>

      <div className="tm-card p-4">
        <h2 className="h5 mb-1">Preferences</h2>
        <p className="small text-secondary">
          Choose which events create a notification for you. Everything is on until you switch it off.
        </p>
        <ul className="list-group list-group-flush">
          {prefs.map((p) => (
            <li key={p.type} className="list-group-item px-0">
              <div className="form-check form-switch">
                <input
                  id={`pref-${p.type}`}
                  className="form-check-input"
                  type="checkbox"
                  role="switch"
                  checked={p.enabled}
                  disabled={busy}
                  onChange={() => void toggle(p)}
                />
                <label className="form-check-label" htmlFor={`pref-${p.type}`}>
                  {p.label}
                </label>
              </div>
            </li>
          ))}
        </ul>
      </div>
    </div>
  );
}