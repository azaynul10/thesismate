import { useCallback, useEffect, useState } from 'react';
import { NavLink, useLocation } from 'react-router-dom';
import { NOTIFICATIONS_CHANGED, notificationsApi } from '../api/notifications';

const REFRESH_MS = 30000;

export default function NotificationBell() {
  const [count, setCount] = useState(0);
  const location = useLocation();

  const refresh = useCallback(async () => {
    try {
      const result = await notificationsApi.unreadCount();
      setCount(result.count);
    } catch {
      // The badge keeps its last value if the request fails.
    }
  }, []);

  useEffect(() => {
    void refresh();
  }, [refresh, location.pathname]);

  useEffect(() => {
    const timer = window.setInterval(() => void refresh(), REFRESH_MS);
    const onChange = () => void refresh();
    window.addEventListener('focus', onChange);
    window.addEventListener(NOTIFICATIONS_CHANGED, onChange);
    return () => {
      window.clearInterval(timer);
      window.removeEventListener('focus', onChange);
      window.removeEventListener(NOTIFICATIONS_CHANGED, onChange);
    };
  }, [refresh]);

  return (
    <NavLink
      to="/notifications"
      className="btn btn-outline-secondary btn-sm"
      aria-label={`Notifications, ${count} unread`}
    >
      Notifications
      {count > 0 && <span className="badge text-bg-danger ms-2">{count > 99 ? '99+' : count}</span>}
    </NavLink>
  );
}