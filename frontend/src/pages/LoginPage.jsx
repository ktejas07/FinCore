/**
 * Sign-In Page — Password & OTP Login (LoginPage.jsx)
 *
 * 1. Previous Flow:
 *    Rendered by `App.jsx` at route `/login` (default landing route when unauthenticated) or via
 *    links from `RegisterPage` and `ForgotPasswordPage`. Receives `onAuthenticated` callback prop.
 *
 * 2. Current Responsibility:
 *    Supports two sign-in tabs controlled by `useState('password')`:
 *    - Password mode: submits email + password.
 *    - OTP mode: sends a rate-limited 6-digit OTP to email or mobile (with an optional sandbox inbox
 *      preview when an email is entered) and verifies it.
 *    Uses `useNavigate` to redirect after login. Security: successful responses store the JWT only
 *    in memory (`saveSession` inside `authApi.js`) while Spring Boot sets the HttpOnly refresh cookie.
 *
 * 3. Next Flow:
 *    Calls `authApi` -> Vite `/api` proxy -> Spring Boot `AuthController`:
 *    - `POST /api/auth/login`
 *    - `POST /api/auth/login/otp/send`
 *    - `POST /api/auth/login/otp/verify`
 *    - `GET /api/auth/sandbox-inbox?email=...`
 *    On success, calls `onAuthenticated()` and navigates to `/dashboard` (`DashboardPage`).
 */
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AuthLayout from '../components/AuthLayout';
import PasswordInput from '../components/PasswordInput';
import { fetchAuthSandboxInbox, loginCustomer, sendLoginOtp, verifyLoginOtp } from '../api/authApi';

export default function LoginPage({ onAuthenticated }) {
  const navigate = useNavigate();
  const [mode, setMode] = useState('password'); // 'password' | 'otp'
  const [form, setForm] = useState({ email: '', password: '' });
  const [identifier, setIdentifier] = useState('');
  const [otpId, setOtpId] = useState(null);
  const [otpCode, setOtpCode] = useState('');
  const [inboxOpen, setInboxOpen] = useState(false);
  const [inboxItems, setInboxItems] = useState([]);
  const [fieldErrors, setFieldErrors] = useState({});
  const [errorMsg, setErrorMsg] = useState('');
  const [successMsg, setSuccessMsg] = useState('');
  const [loading, setLoading] = useState(false);

  // Updates email/password fields in the controlled login form state.
  const handleChange = (e) => {
    setForm((prev) => ({ ...prev, [e.target.name]: e.target.value }));
  };

  // Submits email + password to POST /api/auth/login; caches in-memory JWT and enters /dashboard.
  const handlePasswordSubmit = async (e) => {
    e.preventDefault();
    setErrorMsg('');
    setSuccessMsg('');
    setFieldErrors({});
    setLoading(true);

    try {
      await loginCustomer({ email: form.email.trim(), password: form.password });
      onAuthenticated?.();
      navigate('/dashboard', { replace: true });
    } catch (err) {
      setFieldErrors(err.validationErrors || {});
      setErrorMsg(err.message || 'Login failed. Please check your credentials.');
    } finally {
      setLoading(false);
    }
  };

  // Requests a rate-limited login OTP for the entered email or mobile number.
  const handleSendOtp = async () => {
    setErrorMsg('');
    setSuccessMsg('');
    if (!identifier.trim()) {
      setErrorMsg('Enter your registered email or mobile number.');
      return;
    }
    setLoading(true);
    try {
      const res = await sendLoginOtp(identifier.trim());
      setOtpId(res.otpId);
      setSuccessMsg(res.message);
    } catch (err) {
      setErrorMsg(err.message);
    } finally {
      setLoading(false);
    }
  };

  // Verifies the 6-digit login OTP; caches in-memory JWT on success and enters /dashboard.
  const handleVerifyOtpSubmit = async (e) => {
    e.preventDefault();
    setErrorMsg('');
    setSuccessMsg('');
    setLoading(true);
    try {
      await verifyLoginOtp({
        identifier: identifier.trim(),
        otpId,
        otpCode: otpCode.trim(),
      });
      onAuthenticated?.();
      navigate('/dashboard', { replace: true });
    } catch (err) {
      setErrorMsg(err.message || 'OTP login failed.');
    } finally {
      setLoading(false);
    }
  };

  // Toggles the dev sandbox inbox and loads simulated OTP messages for email identifiers.
  const handleToggleInbox = async () => {
    const next = !inboxOpen;
    setInboxOpen(next);
    if (next && identifier.includes('@')) {
      try {
        setInboxItems(await fetchAuthSandboxInbox(identifier.trim()));
      } catch (err) {
        setErrorMsg(err.message);
      }
    }
  };

  return (
    <AuthLayout
      title="Digital banking, simplified."
      subtitle="Sign in with your password or a rate-limited one-time password (OTP) backed by HttpOnly rotating sessions."
      features={[
        'Password or OTP-based sign-in (email or mobile number)',
        'Rate-limited OTPs (30s cooldown, max 5/hour, IP throttling)',
        'Timing-safe authentication, lockout & real-time login alerts',
      ]}
      footerText="FinCore Digital Banking • Secure Portal"
    >
      <h2>Welcome back</h2>
      <p className="subtitle">Choose your preferred way to sign in to FinCore.</p>

      <div className="tabs-bar" style={{ marginBottom: '1.1rem' }}>
        <button
          type="button"
          className={`tab-btn ${mode === 'password' ? 'active' : ''}`}
          onClick={() => { setMode('password'); setErrorMsg(''); setSuccessMsg(''); }}
        >
          Password Login
        </button>
        <button
          type="button"
          className={`tab-btn ${mode === 'otp' ? 'active' : ''}`}
          onClick={() => { setMode('otp'); setErrorMsg(''); setSuccessMsg(''); }}
        >
          OTP Login
        </button>
      </div>

      {errorMsg && <div className="alert alert-error" role="alert">{errorMsg}</div>}
      {successMsg && <div className="alert alert-success" role="status">{successMsg}</div>}

      {mode === 'password' ? (
        <form onSubmit={handlePasswordSubmit} noValidate>
          <div className="field">
            <label htmlFor="email">Email address</label>
            <input id="email" name="email" type="email" autoComplete="email" placeholder="you@example.com" value={form.email} onChange={handleChange} required />
            <div className="field-error">{fieldErrors.email || ''}</div>
          </div>

          <div className="field">
            <div className="label-row">
              <label htmlFor="password">Password</label>
              <Link to="/forgot-password" className="inline-link">Forgot password?</Link>
            </div>
            <PasswordInput id="password" name="password" autoComplete="current-password" placeholder="Enter your password" value={form.password} onChange={handleChange} required />
            <div className="field-error">{fieldErrors.password || ''}</div>
          </div>

          <button type="submit" className="btn btn-primary" disabled={loading}>
            {loading ? 'Signing in...' : 'Sign In'}
          </button>
        </form>
      ) : (
        <form onSubmit={handleVerifyOtpSubmit} noValidate>
          <div className="field">
            <label htmlFor="otpIdentifier">Registered Email or Mobile</label>
            <input
              id="otpIdentifier"
              type="text"
              placeholder="you@example.com or 10-digit mobile"
              value={identifier}
              onChange={(e) => setIdentifier(e.target.value)}
              required
            />
          </div>

          <div className="otp-actions-row" style={{ marginBottom: '0.9rem' }}>
            <button type="button" className="btn-sm btn-ok" disabled={loading} onClick={handleSendOtp}>
              {otpId ? 'Resend OTP' : 'Send Sign-In OTP'}
            </button>
            {identifier.includes('@') && (
              <button type="button" className="btn-sm btn-link" onClick={handleToggleInbox}>
                {inboxOpen ? 'Hide Sandbox Inbox' : 'View Sandbox Inbox'}
              </button>
            )}
          </div>

          {inboxOpen && (
            <div className="sandbox-inbox" style={{ marginBottom: '0.9rem' }}>
              {inboxItems.length === 0 ? (
                <div className="muted-text">No sandbox messages yet.</div>
              ) : (
                inboxItems.slice(0, 3).map((item) => (
                  <div key={item.notificationId} className="sandbox-msg">
                    <div className="sandbox-msg-title">[{item.channel}] {item.subject}</div>
                    <div>{item.body}</div>
                  </div>
                ))
              )}
            </div>
          )}

          <div className="field">
            <label htmlFor="loginOtpCode">6-Digit OTP</label>
            <input
              id="loginOtpCode"
              type="text"
              maxLength={6}
              placeholder="Enter 6-digit OTP"
              value={otpCode}
              onChange={(e) => setOtpCode(e.target.value)}
              required
            />
          </div>

          <button type="submit" className="btn btn-primary" disabled={loading || !otpId || otpCode.trim().length !== 6}>
            {loading ? 'Verifying...' : 'Verify & Sign In'}
          </button>
        </form>
      )}

      <div className="auth-footer">
        New to FinCore? <Link to="/register">Create an account</Link>
      </div>
    </AuthLayout>
  );
}
