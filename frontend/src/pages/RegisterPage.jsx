/**
 * Customer Registration & Email Verification Page (RegisterPage.jsx)
 *
 * 1. Previous Flow:
 *    Rendered by `App.jsx` at route `/register` (typically reached from the "Create an account"
 *    link on `LoginPage`).
 *
 * 2. Current Responsibility:
 *    Two-phase onboarding managed by `useState('register')` (`phase`):
 *    - `register`: collects full name, email, mobile, PAN (auto-uppercased), simulated Aadhaar,
 *      and strong password (paired with `PasswordInput` and `PasswordStrength`). Checks password
 *      confirmation client-side before sending.
 *    - `verify`: collects the 6-digit email verification OTP to activate the new account, with
 *      Resend OTP and local Sandbox Inbox helpers.
 *    Uses `useNavigate` to redirect to `/login` once verified.
 *
 * 3. Next Flow:
 *    Calls `authApi` -> Vite `/api` proxy -> Spring Boot:
 *    - `POST /api/customers/register` (`CustomerController`)
 *    - `POST /api/auth/verify-registration` (`AuthController`)
 *    - `POST /api/auth/resend-verification` (`AuthController`)
 *    - `GET /api/auth/sandbox-inbox?email=...` (`AuthController`)
 *    After verification succeeds, redirects after ~1.2s to `/login` (`LoginPage`).
 */
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AuthLayout from '../components/AuthLayout';
import PasswordInput from '../components/PasswordInput';
import PasswordStrength from '../components/PasswordStrength';
import {
  fetchAuthSandboxInbox,
  registerCustomer,
  resendVerification,
  verifyRegistration,
} from '../api/authApi';

export default function RegisterPage() {
  const navigate = useNavigate();
  const [phase, setPhase] = useState('register');
  const [form, setForm] = useState({
    fullName: '',
    email: '',
    mobileNumber: '',
    panNumber: '',
    aadhaarNumber: '',
    password: '',
    confirmPassword: '',
  });
  const [otpId, setOtpId] = useState(null);
  const [otpCode, setOtpCode] = useState('');
  const [inboxOpen, setInboxOpen] = useState(false);
  const [inboxItems, setInboxItems] = useState([]);
  const [fieldErrors, setFieldErrors] = useState({});
  const [errorMsg, setErrorMsg] = useState('');
  const [successMsg, setSuccessMsg] = useState('');
  const [loading, setLoading] = useState(false);

  // Updates registration form inputs and auto-uppercases PAN to match standard format.
  const handleChange = (e) => {
    const { name, value } = e.target;
    setForm((prev) => ({
      ...prev,
      [name]: name === 'panNumber' ? value.toUpperCase() : value,
    }));
  };

  // Validates password confirmation client-side, calls POST /api/customers/register,
  // and switches the UI to the 'verify' phase with the returned verificationOtpId.
  const handleRegister = async (e) => {
    e.preventDefault();
    setErrorMsg('');
    setSuccessMsg('');
    setFieldErrors({});

    if (form.password !== form.confirmPassword) {
      setFieldErrors({ confirmPassword: 'Passwords do not match' });
      return;
    }

    setLoading(true);
    try {
      const data = await registerCustomer({
        fullName: form.fullName.trim(),
        email: form.email.trim(),
        mobileNumber: form.mobileNumber.trim(),
        panNumber: form.panNumber.trim().toUpperCase(),
        aadhaarNumber: form.aadhaarNumber.trim(),
        password: form.password,
      });
      setOtpId(data.verificationOtpId);
      setSuccessMsg(data.message || 'Verification OTP sent. Please verify your email.');
      setPhase('verify');
    } catch (err) {
      setFieldErrors(err.validationErrors || {});
      setErrorMsg(err.message || 'Registration failed. Please review the form.');
    } finally {
      setLoading(false);
    }
  };

  // Submits the 6-digit email OTP to activate the account, then redirects to /login.
  const handleVerify = async (e) => {
    e.preventDefault();
    setErrorMsg('');
    setSuccessMsg('');
    setLoading(true);
    try {
      const res = await verifyRegistration({
        email: form.email.trim(),
        otpId,
        otpCode: otpCode.trim(),
      });
      setSuccessMsg(res.message || 'Email verified! Redirecting to login...');
      setTimeout(() => navigate('/login'), 1200);
    } catch (err) {
      setErrorMsg(err.message || 'Verification failed.');
    } finally {
      setLoading(false);
    }
  };

  // Requests a new registration OTP and refreshes the sandbox inbox if it is currently open.
  const handleResend = async () => {
    setErrorMsg('');
    try {
      const res = await resendVerification(form.email.trim());
      if (res.otpId) setOtpId(res.otpId);
      setSuccessMsg(res.message);
      if (inboxOpen) setInboxItems(await fetchAuthSandboxInbox(form.email.trim()));
    } catch (err) {
      setErrorMsg(err.message);
    }
  };

  // Toggles the local sandbox inbox to inspect simulated verification OTP emails.
  const handleToggleInbox = async () => {
    const next = !inboxOpen;
    setInboxOpen(next);
    if (next) {
      try {
        setInboxItems(await fetchAuthSandboxInbox(form.email.trim()));
      } catch (err) {
        setErrorMsg(err.message);
      }
    }
  };

  return (
    <AuthLayout
      title="Open your digital banking profile."
      subtitle="Register with verified email, unique mobile, PAN, and simulated Aadhaar KYC (stored hashed & masked)."
      features={[
        'Unique email, mobile, PAN & SHA-256 hashed Aadhaar KYC',
        'Rate-limited OTP verification (30s cooldown, max 5/hour)',
        'Strong password policy & automatic CUSTOMER RBAC role',
      ]}
      footerText="FinCore Digital Banking • Secure Onboarding"
    >
      <h2>{phase === 'register' ? 'Create account' : 'Verify your email'}</h2>
      <p className="subtitle">
        {phase === 'register'
          ? 'Complete your KYC & login details to join FinCore.'
          : `Enter the 6-digit OTP sent to ${form.email.trim()}.`}
      </p>

      {errorMsg && <div className="alert alert-error" role="alert">{errorMsg}</div>}
      {successMsg && <div className="alert alert-success" role="status">{successMsg}</div>}

      {phase === 'register' ? (
        <form onSubmit={handleRegister} noValidate>
          <div className="field">
            <label htmlFor="fullName">Full name</label>
            <input id="fullName" name="fullName" type="text" maxLength={100} placeholder="Tejas Sharma" value={form.fullName} onChange={handleChange} required />
            <div className="field-error">{fieldErrors.fullName || ''}</div>
          </div>

          <div className="field">
            <label htmlFor="email">Email address</label>
            <input id="email" name="email" type="email" maxLength={150} placeholder="you@example.com" value={form.email} onChange={handleChange} required />
            <div className="field-error">{fieldErrors.email || ''}</div>
          </div>

          <div className="field">
            <label htmlFor="mobileNumber">Mobile number</label>
            <input id="mobileNumber" name="mobileNumber" type="tel" placeholder="10 to 15 digits" value={form.mobileNumber} onChange={handleChange} required />
            <div className="field-error">{fieldErrors.mobileNumber || ''}</div>
          </div>

          <div className="field">
            <label htmlFor="panNumber">PAN number (KYC)</label>
            <input id="panNumber" name="panNumber" type="text" maxLength={10} placeholder="ABCDE1234F" value={form.panNumber} onChange={handleChange} required />
            <div className="field-error">{fieldErrors.panNumber || ''}</div>
          </div>

          <div className="field">
            <label htmlFor="aadhaarNumber">Aadhaar number (Simulated KYC)</label>
            <input id="aadhaarNumber" name="aadhaarNumber" type="text" maxLength={12} placeholder="12-digit number (stored hashed)" value={form.aadhaarNumber} onChange={handleChange} required />
            <div className="field-error">{fieldErrors.aadhaarNumber || ''}</div>
          </div>

          <div className="field">
            <label htmlFor="password">Password</label>
            <PasswordInput id="password" name="password" autoComplete="new-password" minLength={12} placeholder="Strong password (12+ chars)" value={form.password} onChange={handleChange} required />
            <PasswordStrength password={form.password} />
            <div className="field-error">{fieldErrors.password || ''}</div>
          </div>

          <div className="field">
            <label htmlFor="confirmPassword">Confirm password</label>
            <PasswordInput id="confirmPassword" name="confirmPassword" autoComplete="new-password" placeholder="Re-enter your password" value={form.confirmPassword} onChange={handleChange} required />
            <div className="field-error">{fieldErrors.confirmPassword || ''}</div>
          </div>

          <button type="submit" className="btn btn-primary" disabled={loading}>
            {loading ? 'Creating account...' : 'Create Account'}
          </button>
        </form>
      ) : (
        <form onSubmit={handleVerify} noValidate>
          <div className="field">
            <label htmlFor="otpCode">6-Digit Verification OTP</label>
            <input id="otpCode" type="text" maxLength={6} placeholder="Enter 6-digit OTP" value={otpCode} onChange={(e) => setOtpCode(e.target.value)} required />
          </div>

          <button type="submit" className="btn btn-primary" disabled={loading || otpCode.trim().length !== 6}>
            {loading ? 'Verifying...' : 'Verify & Activate Account'}
          </button>

          <div className="otp-actions-row" style={{ marginTop: '0.85rem' }}>
            <button type="button" className="btn-sm btn-ok" onClick={handleResend}>Resend OTP</button>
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
                    <div className="sandbox-msg-title">[{item.channel}] {item.subject}</div>
                    <div>{item.body}</div>
                  </div>
                ))
              )}
            </div>
          )}
        </form>
      )}

      <div className="auth-footer">
        Already have an account? <Link to="/login">Sign in</Link>
      </div>
    </AuthLayout>
  );
}
