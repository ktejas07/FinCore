/**
 * Security & Session Management Page (SecurityPage.jsx)
 *
 * 1. Previous Flow:
 *    Rendered by `App.jsx` at protected route `/security` (via `AppShell` sidebar link or
 *    `DashboardPage` quick link). Receives `onLoggedOut` callback prop.
 *
 * 2. Current Responsibility:
 *    Lets authenticated users change their password (`PasswordInput` + `PasswordStrength`) and
 *    revoke all active device sessions ("Sign out from all devices"). Also summarizes FinCore's
 *    core security posture (in-memory JWT, HttpOnly rotating refresh cookie, brute-force lockout).
 *    Uses `useState` for form/feedback state and `useNavigate` to return to `/login`.
 *
 * 3. Next Flow:
 *    Calls `authApi` -> Vite `/api` proxy -> Spring Boot `AuthController`:
 *    - `POST /api/auth/change-password` (clears in-memory session and redirects to `/login`).
 *    - `POST /api/auth/logout-all` (revokes all refresh tokens, clears session, redirects to `/login`).
 */
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import AppShell from '../components/AppShell';
import PasswordInput from '../components/PasswordInput';
import PasswordStrength from '../components/PasswordStrength';
import { changePassword, logoutAllDevices } from '../api/authApi';

export default function SecurityPage({ onLoggedOut }) {
  const navigate = useNavigate();
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [feedback, setFeedback] = useState({ type: '', text: '' });
  const [busy, setBusy] = useState(false);

  // Verifies new password confirmation, calls POST /api/auth/change-password (which clears the
  // in-memory session), notifies App.jsx via onLoggedOut(), and redirects to /login.
  const handleChangePassword = async (e) => {
    e.preventDefault();
    setFeedback({ type: '', text: '' });

    if (newPassword !== confirmPassword) {
      setFeedback({ type: 'error', text: 'New passwords do not match.' });
      return;
    }

    setBusy(true);
    try {
      const res = await changePassword({ currentPassword, newPassword });
      setFeedback({ type: 'success', text: res.message });
      onLoggedOut?.();
      setTimeout(() => navigate('/login', { replace: true }), 1300);
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    } finally {
      setBusy(false);
    }
  };

  // Revokes refresh-token sessions on every device (POST /api/auth/logout-all) and returns to /login.
  const handleLogoutAll = async () => {
    await logoutAllDevices();
    onLoggedOut?.();
    navigate('/login', { replace: true });
  };

  return (
    <AppShell
      title="Security & Sessions"
      subtitle="Manage your password, active refresh-token sessions, and device protection."
      onLoggedOut={onLoggedOut}
    >
      <section className="dashboard-split">
        <div className="panel-card">
          <h2 className="section-title">Change Password</h2>
          {feedback.text && (
            <div className={`alert ${feedback.type === 'error' ? 'alert-error' : 'alert-success'}`}>
              {feedback.text}
            </div>
          )}
          <form onSubmit={handleChangePassword}>
            <div className="field">
              <label htmlFor="currentPassword">Current password</label>
              <PasswordInput
                id="currentPassword"
                name="currentPassword"
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
                required
              />
            </div>

            <div className="field">
              <label htmlFor="secNewPassword">New password</label>
              <PasswordInput
                id="secNewPassword"
                name="newPassword"
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
                required
              />
              <PasswordStrength password={newPassword} />
            </div>

            <div className="field">
              <label htmlFor="secConfirmPassword">Confirm new password</label>
              <PasswordInput
                id="secConfirmPassword"
                name="confirmPassword"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                required
              />
            </div>

            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? 'Updating...' : 'Update Password'}
            </button>
          </form>
        </div>

        <div className="panel-card">
          <h2 className="section-title">Session &amp; Device Protection</h2>
          <div className="security-info-list">
            <div className="security-info-item">
              <strong>Access Token Storage</strong>
              <span className="muted-text">In-memory JWT (not exposed in localStorage)</span>
            </div>
            <div className="security-info-item">
              <strong>Refresh Token Rotation</strong>
              <span className="muted-text">HttpOnly, SameSite=Strict cookie with reuse detection</span>
            </div>
            <div className="security-info-item">
              <strong>Brute-Force Lockout</strong>
              <span className="muted-text">Auto-lock for 15 minutes after 5 failed attempts</span>
            </div>
          </div>
          <button
            type="button"
            className="btn-sm btn-danger"
            style={{ marginTop: '1.25rem' }}
            onClick={handleLogoutAll}
          >
            Sign out from all devices
          </button>
        </div>
      </section>
    </AppShell>
  );
}
