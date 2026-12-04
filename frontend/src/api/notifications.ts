import { api } from './client';

export const NOTIFICATIONS_CHANGED = 'notifications-changed';

export interface NotificationItem {
  id: number;
  type: string;
  typeLabel: string;
  title: string;
  message: string;
  link: string | null;
  read: boolean;
  createdAt: string;
  readAt: string | null;
}

export interface NotificationPreference {
  type: string;
  label: string;
  enabled: boolean;
}

export function announceNotificationChange() {
  window.dispatchEvent(new Event(NOTIFICATIONS_CHANGED));
}

export const notificationsApi = {
  list: (unreadOnly: boolean, limit = 50) =>
    api<NotificationItem[]>(`/notifications?unreadOnly=${unreadOnly}&limit=${limit}`),
  unreadCount: () => api<{ count: number }>('/notifications/unread-count'),
  markRead: (id: number) =>
    api<NotificationItem>(`/notifications/${id}/read`, { method: 'POST' }),
  markAllRead: () => api<{ updated: number }>('/notifications/read-all', { method: 'POST' }),
  preferences: () => api<NotificationPreference[]>('/notifications/preferences'),
  updatePreference: (type: string, enabled: boolean) =>
    api<NotificationPreference>('/notifications/preferences', {
      method: 'PUT',
      body: JSON.stringify({ type, enabled }),
    }),
};