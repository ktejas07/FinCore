/**
 * Account Recovery / Forgot Password Page (ForgotPasswordPage.jsx)
 *
 * 1. Previous Flow:
 *    Rendered by `App.jsx` at route `/forgot-password` (reached via the "Forgot password?" link
 *    on `LoginPage`).
 *
 * 2. Current Responsibility:
 *    Implements a 2-step recovery flow using `useState(1)` (`step`):
 *    - Step 1: accepts the registered email and requests a time-limited reset OTP.
 *    - Step 2: accepts the 6-digit OTP plus new/confirmed password (with `PasswordStrength`).
 *    Uses `useNavigate` to redirect back to `/login` after reset. Security: backend uses
 *    anti-enumeration responses, single-use hashed OTPs, and revokes all refresh tokens on reset.
 *
 * 3. Next Flow:
 *    Calls `authApi` -> Vite `/api` proxy -> Spring Boot `AuthController`:
 *    - `POST /api/auth/forgot-password`
 *    - `POST /api/auth/reset-password`
 *    - `GET /api/auth/sandbox-inbox?email=...`
 *    On success, redirects after ~1.5s to `/login` (`LoginPage`).
 */
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AuthLayout from '../components/AuthLayout';
import PasswordInput from '../components/PasswordInput';
import PasswordStrength from '../components/PasswordStrength';
import { fetchAuthSandboxInbox, forgotPassword, resetPassword } from '../api/authApi';

export default function ForgotPasswordPage() {
  const navigate = useNavigate();
  const [step, setStep] = useState(1);
  const [email, setEmail] = useState('');
  const [otpId, setOtpId] = useState(null);
  const [otpCode, setOtpCode] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [inboxOpen, setInboxOpen] = useState(false);
  const [inboxItems, setInboxItems] = useState([]);
  const [errorMsg, setErrorMsg] = useState('');
  const [successMsg, setSuccessMsg] = useState('');
  const [loading, setLoading] = useState(false);

  // Step 1: asks the backend to issue a reset OTP for the entered email, then advances to Step 2.
  const handleRequestOtp = async (e) => {
    e.preventDefault();
    setErrorMsg('');
    setSuccessMsg('');
    setLoading(true);
    try {
      const res = await forgotPassword(email.trim());
      setOtpId(res.otpId);
      setSuccessMsg(res.message);
      setStep(2);
    } catch (err) {
      setErrorMsg(err.message);
    } finally {
      setLoading(false);
    }
  };

  // Step 2: checks password match client-side, calls POST /api/auth/reset-password, and redirects to /login.
  const handleReset = async (e) => {
    e.preventDefault();
    setErrorMsg('');
    setSuccessMsg('');
    if (newPassword !== confirmPassword) {
      setErrorMsg('Passwords do not match.');
      return;
    }
    setLoading(true);
    try {
      const res = await resetPassword({
        email: email.trim(),
        otpId,
        otpCode: otpCode.trim(),
        newPassword,
      });
      setSuccessMsg(res.message);
      setTimeout(() => navigate('/login'), 1500);
    } catch (err) {
      setErrorMsg(err.message);
    } finally {
      setLoading(false);
    }
  };

  // Toggles the sandbox inbox to view simulated password-reset OTP emails during local testing.
  const handleToggleInbox = async () => {
    const next = !inboxOpen;
    setInboxOpen(next);
    if (next) {
      try {
        const items = await fetchAuthSandboxInbox(email.trim());
        setInboxItems(items);
      } catch (err) {
        setErrorMsg(err.message);
      }
    }
  };

  return (
    <AuthLayout
      title="Recover your account safely."
      subtitle="Verify your identity with a time-limited OTP and set a strong new password. All existing sessions will be signed out."
      features={[
        'Anti-enumeration forgot-password responses',
        'Single-use BCrypt-hashed reset OTPs with 5-min expiry',
        'Revokes all refresh tokens automatically after reset',
      ]}
      footerText="FinCore Digital Banking • Account Recovery"
    >
      <h2>{step === 1 ? 'Forgot password' : 'Set new password'}</h2>
      <p className="subtitle">
        {step === 1
          ? 'Enter your registered email to receive a reset OTP.'
          : 'Enter the 6-digit OTP and your new strong password.'}
      </p>

      {errorMsg && <div className="alert alert-error">{errorMsg}</div>}
      {successMsg && <div className="alert alert-success">{successMsg}</div>}

      {step === 1 ? (
        <form onSubmit={handleRequestOtp}>
          <div className="field">
            <label htmlFor="resetEmail">Registered email</label>
            <input
              id="resetEmail"
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="you@example.com"
              required
            />
          </div>
          <button type="submit" className="btn btn-primary" disabled={loading}>
            {loading ? 'Sending OTP...' : 'Send Reset OTP'}
          </button>
        </form>
      ) : (
        <form onSubmit={handleReset}>
          <div className="field">
            <label htmlFor="resetOtp">6-Digit OTP</label>
            <input
              id="resetOtp"
              type="text"
              maxLength={6}
              value={otpCode}
              onChange={(e) => setOtpCode(e.target.value)}
              placeholder="Enter 6-digit OTP"
              required
            />
          </div>

          <div className="field">
            <label htmlFor="newPassword">New password</label>
            <PasswordInput
              id="newPassword"
              name="newPassword"
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              placeholder="Strong password (12+ chars)"
              required
            />
            <PasswordStrength password={newPassword} />
          </div>

          <div className="field">
            <label htmlFor="confirmNewPassword">Confirm new password</label>
            <PasswordInput
              id="confirmNewPassword"
              name="confirmNewPassword"
              value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)}
              placeholder="Re-enter new password"
              required
            />
          </div>

          <button type="submit" className="btn btn-primary" disabled={loading || !otpId}>
            {loading ? 'Resetting...' : 'Reset Password'}
          </button>

          <div className="otp-actions-row" style={{ marginTop: '0.85rem' }}>
            <button type="button" className="btn-sm btn-link" onClick={handleToggleInbox}>
              {inboxOpen ? 'Hide Sandbox Inbox' : 'View Sandbox Inbox'}
            </button>
          </div>

          {inboxOpen && (
            <div className="sandbox-inbox">
              {inboxItems.length === 0 ? (
                <div className="muted-text">No sandbox messages yet.</div>
              ) : (
                inboxItems.slice(0, 3).map((item) => (
                  <div key={item.notificationId} className="sandbox-msg">
                    <div className="sandbox-msg-title">
                      [{item.channel}] {item.subject}
                    </div>
                    <div>{item.body}</div>
                  </div>
                ))
              )}
            </div>
          )}
        </form>
      )}

      <div className="auth-footer">
        <Link to="/login">Back to Sign In</Link>
      </div>
    </AuthLayout>
  );
}
