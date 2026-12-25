/**
 * Notification Center Page (NotificationsPage.jsx)
 *
 * 1. Previous Flow:
 *    Rendered by `App.jsx` at protected route `/notifications` (via `AppShell` sidebar link,
 *    topbar Alerts button, or `DashboardPage` quick link). Receives `onLoggedOut`.
 *
 * 2. Current Responsibility:
 *    Displays Email (SMTP) and SMS (Twilio) delivery KPIs plus a 3-tab interface (`tab`):
 *    - `center`: filterable delivery history (`ALL` / `EMAIL` / `SMS`) with mark-read controls.
 *    - `prefs`: Email/SMS alert toggle preferences (mandatory OTP alerts remain always on).
 *    - `test`: live/sandbox test dispatch and provider environment-variable setup guide.
 *    Hooks: `useState`, `useCallback` (`loadAll`), and `useEffect` (reloads whenever `channel` changes).
 *
 * 3. Next Flow:
 *    Calls `notificationApi` -> Vite `/api` proxy -> Spring Boot `NotificationController`:
 *    - `GET /api/notifications?channel=...`, `PATCH /api/notifications/{id}/read`,
 *      `PATCH /api/notifications/read-all`, `GET /api/notifications/preferences`,
 *      `PUT /api/notifications/preferences`, `POST /api/notifications/test`.
 */
import { useCallback, useEffect, useState } from 'react';
import AppShell from '../components/AppShell';
import {
  fetchNotificationPreferences,
  fetchNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  sendTestNotification,
  updateNotificationPreferences,
} from '../api/notificationApi';

const PREF_ROWS = [
  {
    title: 'Login & Security Alerts',
    desc: 'Instant alerts for sign-ins, password resets, and suspicious activity.',
    emailKey: 'emailLoginAlerts',
    smsKey: 'smsLoginAlerts',
  },
  {
    title: 'Account Status Alerts',
    desc: 'Notifications when accounts are opened, frozen, unfrozen, or closed.',
    emailKey: 'emailAcctAlerts',
    smsKey: 'smsAcctAlerts',
  },
  {
    title: 'Transaction & Transfer Alerts',
    desc: 'Debit/credit confirmations and beneficiary activation alerts.',
    emailKey: 'emailTxnAlerts',
    smsKey: 'smsTxnAlerts',
  },
];

export default function NotificationsPage({ onLoggedOut }) {
  const [tab, setTab] = useState('center'); // 'center' | 'prefs' | 'test'
  const [channel, setChannel] = useState('ALL');
  const [summary, setSummary] = useState(null);
  const [prefs, setPrefs] = useState(null);
  const [feedback, setFeedback] = useState({ type: '', text: '' });
  const [busy, setBusy] = useState(false);

  // Loads filtered notification history and user alert preferences together via Promise.all.
  const loadAll = useCallback(async (filter = channel) => {
    try {
      const [sum, p] = await Promise.all([
        fetchNotifications(filter),
        fetchNotificationPreferences(),
      ]);
      setSummary(sum);
      setPrefs(p);
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    }
  }, [channel]);

  // Fetches notifications on mount and whenever the channel filter pill changes.
  useEffect(() => {
    loadAll(channel);
  }, [channel, loadAll]);

  // Marks a single notification as read and refreshes the delivery summary.
  const handleMarkRead = async (id) => {
    try {
      await markNotificationRead(id);
      await loadAll(channel);
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    }
  };

  // Marks all unread notifications as read and refreshes the list.
  const handleMarkAllRead = async () => {
    try {
      await markAllNotificationsRead();
      setFeedback({ type: 'success', text: 'All notifications marked as read.' });
      await loadAll(channel);
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    }
  };

  // Persists the toggled Email/SMS alert preferences to the backend.
  const handleSavePrefs = async () => {
    setBusy(true);
    setFeedback({ type: '', text: '' });
    try {
      const saved = await updateNotificationPreferences(prefs);
      setPrefs(saved);
      setFeedback({ type: 'success', text: 'Alert preferences updated.' });
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    } finally {
      setBusy(false);
    }
  };

  // Sends a test EMAIL or SMS notification and clearly reports whether it hit SANDBOX or a live provider.
  const handleTestSend = async (targetChannel) => {
    setBusy(true);
    setFeedback({ type: '', text: '' });
    try {
      const res = await sendTestNotification(targetChannel);
      if (res.status === 'SENT') {
        if (res.provider === 'SANDBOX') {
          setFeedback({
            type: 'error',
            text: `Saved to local SANDBOX only (no real ${targetChannel} sent). Configure your ${
              targetChannel === 'EMAIL' ? 'Gmail SMTP' : 'Twilio SMS'
            } environment variables in IntelliJ and restart the backend.`,
          });
        } else {
          setFeedback({
            type: 'success',
            text: `Live ${targetChannel} delivered via ${res.provider} to ${res.maskedRecipient}!`,
          });
        }
      } else {
        setFeedback({
          type: 'error',
          text: `Test ${targetChannel} failed: ${res.errorMessage || 'Check provider credentials.'}`,
        });
      }
      await loadAll(channel);
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    } finally {
      setBusy(false);
    }
  };

  return (
    <AppShell
      title="Notification Center"
      subtitle="Real-time Email (SMTP) & SMS (Twilio) delivery history, alert preferences, and live channel testing."
      onLoggedOut={onLoggedOut}
    >
      <section className="kpi-grid">
        <div className="kpi-card kpi-navy">
          <div className="kpi-label">Total Dispatched</div>
          <div className="kpi-value">{summary?.totalCount ?? 0}</div>
          <div className="kpi-foot">{summary?.unreadCount ?? 0} unread alerts</div>
        </div>
        <div className="kpi-card kpi-green">
          <div className="kpi-label">Delivered</div>
          <div className="kpi-value">{summary?.sentCount ?? 0}</div>
          <div className="kpi-foot">{summary?.failedCount ?? 0} failed</div>
        </div>
        <div className="kpi-card kpi-purple">
          <div className="kpi-label">Email Channel</div>
          <div className="kpi-value">{summary?.activeEmailProvider ?? 'SANDBOX'}</div>
          <div className="kpi-foot">
            {summary?.emailLiveConfigured ? 'Gmail / SMTP ready' : 'Using local sandbox'}
          </div>
        </div>
        <div className="kpi-card kpi-teal">
          <div className="kpi-label">SMS Channel</div>
          <div className="kpi-value">{summary?.activeSmsProvider ?? 'SANDBOX'}</div>
          <div className="kpi-foot">
            {summary?.smsLiveConfigured ? 'Twilio API ready' : 'Using local sandbox'}
          </div>
        </div>
      </section>

      {summary && !summary.emailLiveConfigured && (
        <div className="alert alert-error">
          <strong>Email Sandbox Mode:</strong> Real Email (Gmail SMTP) is not configured yet —
          messages are saved to Oracle <code>SANDBOX_NOTIFICATIONS</code>. Open{' '}
          <strong>Channel Setup &amp; Test</strong> for setup instructions.
        </div>
      )}

      {summary && summary.emailLiveConfigured && summary.activeSmsProvider === 'SANDBOX' && (
        <div className="alert alert-info">
          <strong>Live Email (SMTP) Active</strong> &bull; SMS is running in <strong>SANDBOX</strong>{' '}
          mode (view simulated SMS OTPs in the Sandbox Inbox).
        </div>
      )}

      {feedback.text && (
        <div className={`alert ${feedback.type === 'error' ? 'alert-error' : 'alert-success'}`}>
          {feedback.text}
        </div>
      )}

      <div className="tabs-bar">
        <button
          type="button"
          className={`tab-btn ${tab === 'center' ? 'active' : ''}`}
          onClick={() => setTab('center')}
        >
          Delivery History
        </button>
        <button
          type="button"
          className={`tab-btn ${tab === 'prefs' ? 'active' : ''}`}
          onClick={() => setTab('prefs')}
        >
          Alert Preferences
        </button>
        <button
          type="button"
          className={`tab-btn ${tab === 'test' ? 'active' : ''}`}
          onClick={() => setTab('test')}
        >
          Channel Setup &amp; Test
        </button>
      </div>

      {tab === 'center' && (
        <div className="panel-card">
          <div className="panel-header">
            <div className="filter-pills">
              {['ALL', 'EMAIL', 'SMS'].map((c) => (
                <button
                  key={c}
                  type="button"
                  className={`filter-pill ${channel === c ? 'active' : ''}`}
                  onClick={() => setChannel(c)}
                >
                  {c}
                </button>
              ))}
            </div>
            {(summary?.unreadCount ?? 0) > 0 && (
              <button type="button" className="btn-sm btn-link" onClick={handleMarkAllRead}>
                Mark all read
              </button>
            )}
          </div>

          {!summary || summary.notifications.length === 0 ? (
            <p className="muted-text">No notifications recorded yet. Trigger an OTP or send a test alert.</p>
          ) : (
            <div className="notif-list">
              {summary.notifications.map((n) => (
                <article key={n.notificationId} className={`notif-item ${n.read ? '' : 'unread'}`}>
                  <div className="notif-item-top">
                    <div className="badge-row">
                      <span className={`channel-badge ch-${n.channel.toLowerCase()}`}>{n.channel}</span>
                      <span className="event-badge">{n.eventType}</span>
                      <span className="provider-badge">{n.provider}</span>
                      <span className={`status-badge status-${n.status.toLowerCase()}`}>{n.status}</span>
                    </div>
                    <span className="field-hint">{new Date(n.createdAt).toLocaleString()}</span>
                  </div>
                  <div className="notif-subject">{n.subject}</div>
                  <p className="notif-body">{n.message}</p>
                  <div className="notif-footer">
                    <span className="muted-text">
                      To: {n.maskedRecipient}
                      {n.providerMessageId ? ` • Ref: ${n.providerMessageId}` : ''}
                    </span>
                    {!n.read && (
                      <button
                        type="button"
                        className="btn-sm btn-link"
                        onClick={() => handleMarkRead(n.notificationId)}
                      >
                        Mark read
                      </button>
                    )}
                  </div>
                  {n.errorMessage && <div className="field-error">{n.errorMessage}</div>}
                </article>
              ))}
            </div>
          )}
        </div>
      )}

      {tab === 'prefs' && prefs && (
        <div className="panel-card">
          <h2 className="section-title">Channel Preferences</h2>
          <p className="muted-text" style={{ marginBottom: '1rem' }}>
            One-time passwords (OTPs) for KYC, beneficiary activation, and account unfreezing are
            mandatory security messages and are always delivered.
          </p>

          <div className="pref-table">
            <div className="pref-row pref-head">
              <span>Alert Category</span>
              <span>Email</span>
              <span>SMS</span>
            </div>
            {PREF_ROWS.map((row) => (
              <div key={row.title} className="pref-row">
                <div>
                  <strong>{row.title}</strong>
                  <div className="muted-text">{row.desc}</div>
                </div>
                <label className="switch">
                  <input
                    type="checkbox"
                    checked={prefs[row.emailKey]}
                    onChange={(e) => setPrefs({ ...prefs, [row.emailKey]: e.target.checked })}
                  />
                  <span className="slider" />
                </label>
                <label className="switch">
                  <input
                    type="checkbox"
                    checked={prefs[row.smsKey]}
                    onChange={(e) => setPrefs({ ...prefs, [row.smsKey]: e.target.checked })}
                  />
                  <span className="slider" />
                </label>
              </div>
            ))}
          </div>

          <button
            type="button"
            className="btn btn-primary"
            style={{ maxWidth: '220px', marginTop: '1.25rem' }}
            disabled={busy}
            onClick={handleSavePrefs}
          >
            {busy ? 'Saving...' : 'Save Preferences'}
          </button>
        </div>
      )}

      {tab === 'test' && (
        <div className="dashboard-split">
          <div className="panel-card">
            <h2 className="section-title">Live Test Dispatch</h2>
            <p className="muted-text" style={{ marginBottom: '1rem' }}>
              Send a real test message to your registered email or mobile number using the active
              provider ({summary?.activeEmailProvider} / {summary?.activeSmsProvider}).
            </p>
            <div className="account-actions">
              <button
                type="button"
                className="btn btn-primary"
                disabled={busy}
                onClick={() => handleTestSend('EMAIL')}
              >
                Send Test Email
              </button>
              <button
                type="button"
                className="btn-secondary"
                disabled={busy}
                onClick={() => handleTestSend('SMS')}
              >
                Send Test SMS
              </button>
            </div>
          </div>

          <div className="panel-card">
            <h2 className="section-title">Free Provider Setup (Env Vars)</h2>
            <div className="env-guide">
              <strong>Gmail SMTP (Free Real-Time Email)</strong>
              <pre>{`FINCORE_EMAIL_PROVIDER=SMTP
FINCORE_MAIL_USERNAME=yourgmail@gmail.com
FINCORE_MAIL_PASSWORD=your_16_char_app_password`}</pre>
              <strong style={{ marginTop: '0.75rem', display: 'block' }}>Twilio Free Trial (Real-Time SMS)</strong>
              <pre>{`FINCORE_SMS_PROVIDER=TWILIO
FINCORE_TWILIO_SID=ACxxxxxxxxxxxxxxxx
FINCORE_TWILIO_AUTH_TOKEN=xxxxxxxxxxxx
FINCORE_TWILIO_FROM=+1XXXXXXXXXX`}</pre>
            </div>
          </div>
        </div>
      )}
    </AppShell>
  );
}
