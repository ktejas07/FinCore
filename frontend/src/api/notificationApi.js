/**
 * Notification & Alert Preferences API Helper (notificationApi.js)
 *
 * 1. Previous Flow:
 *    Called by `AppShell.jsx` (unread badge count) and `NotificationsPage.jsx`
 *    (delivery history, mark read, channel preferences, and live test dispatch).
 *
 * 2. Current Responsibility:
 *    Uses `authorizedFetch` from `authApi.js` so every request sends the in-memory JWT,
 *    HttpOnly refresh cookie (`credentials: 'include'`), and retries once on 401 expiry.
 *
 * 3. Next Flow:
 *    Calls Vite `/api` proxy -> Spring Boot `NotificationController` under `/api/notifications`:
 *    `GET ?channel=...`, `GET /unread-count`, `PATCH /{id}/read`, `PATCH /read-all`,
 *    `GET /preferences`, `PUT /preferences`, and `POST /test`.
 */
import { authorizedFetch } from './authApi';

// Fetches notification history filtered by channel ('ALL', 'EMAIL', or 'SMS').
export function fetchNotifications(channel = 'ALL') {
  return authorizedFetch(`/api/notifications?channel=${encodeURIComponent(channel)}`);
}

// Fetches the unread notification count shown on the sidebar and topbar badges (GET /api/notifications/unread-count).
export function fetchUnreadCount() {
  return authorizedFetch('/api/notifications/unread-count');
}

// Marks one notification as read (PATCH /api/notifications/{notificationId}/read).
export function markNotificationRead(notificationId) {
  return authorizedFetch(`/api/notifications/${notificationId}/read`, {
    method: 'PATCH',
  });
}

// Marks every unread notification for the current customer as read (PATCH /api/notifications/read-all).
export function markAllNotificationsRead() {
  return authorizedFetch('/api/notifications/read-all', {
    method: 'PATCH',
  });
}

// Loads Email/SMS alert toggle preferences (GET /api/notifications/preferences).
export function fetchNotificationPreferences() {
  return authorizedFetch('/api/notifications/preferences');
}

// Saves updated Email/SMS alert preferences (PUT /api/notifications/preferences).
export function updateNotificationPreferences(payload) {
  return authorizedFetch('/api/notifications/preferences', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

// Triggers a live or sandbox test notification for 'EMAIL' or 'SMS' (POST /api/notifications/test).
export function sendTestNotification(channel) {
  return authorizedFetch('/api/notifications/test', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ channel }),
  });
}
