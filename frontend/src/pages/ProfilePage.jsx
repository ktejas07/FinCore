/**
 * Customer Profile & KYC Page (ProfilePage.jsx)
 *
 * 1. Previous Flow:
 *    Rendered by `App.jsx` at protected route `/profile` (via `AppShell` sidebar navigation).
 *    Receives `onLoggedOut` callback prop.
 *
 * 2. Current Responsibility:
 *    Manages two distinct update workflows with `useState`, `useCallback` (`load`), and `useEffect`:
 *    - Personal & KYC form: updates full name and optionally replaces PAN/Aadhaar (backend stores
 *      Aadhaar hashed and returns only masked PAN/Aadhaar strings).
 *    - OTP-verified contact updates: changing email or mobile number requires sending and verifying
 *      a 6-digit OTP first so security/recovery channels cannot be hijacked without proof.
 *    Also includes a toggleable Sandbox Inbox preview for local testing.
 *
 * 3. Next Flow:
 *    Calls `profileApi` and `otpApi` -> Vite `/api` proxy -> Spring Boot:
 *    - `GET /api/customers/profile`, `PUT /api/customers/profile`,
 *      `POST /api/customers/profile/email/send-otp`, `POST /api/customers/profile/email/verify`,
 *      `POST /api/customers/profile/mobile/send-otp`, `POST /api/customers/profile/mobile/verify`
 *      (`CustomerController`)
 *    - `GET /api/otp/sandbox-inbox` (`OtpController`)
 */
import { useCallback, useEffect, useState } from 'react';
import AppShell from '../components/AppShell';
import {
  confirmEmailChange,
  confirmMobileChange,
  fetchProfile,
  requestEmailChangeOtp,
  requestMobileChangeOtp,
  updateProfile,
} from '../api/profileApi';
import { fetchSandboxInbox } from '../api/otpApi';

export default function ProfilePage({ onLoggedOut }) {
  const [profile, setProfile] = useState(null);
  const [fullName, setFullName] = useState('');
  const [panNumber, setPanNumber] = useState('');
  const [aadhaarNumber, setAadhaarNumber] = useState('');

  const [newEmail, setNewEmail] = useState('');
  const [emailOtpId, setEmailOtpId] = useState(null);
  const [emailOtpCode, setEmailOtpCode] = useState('');

  const [newMobile, setNewMobile] = useState('');
  const [mobileOtpId, setMobileOtpId] = useState(null);
  const [mobileOtpCode, setMobileOtpCode] = useState('');

  const [inboxOpen, setInboxOpen] = useState(false);
  const [inboxItems, setInboxItems] = useState([]);
  const [feedback, setFeedback] = useState({ type: '', text: '' });
  const [busy, setBusy] = useState(false);

  // Loads the customer profile and populates the editable fullName input.
  const load = useCallback(async () => {
    try {
      const data = await fetchProfile();
      setProfile(data);
      setFullName(data.fullName || '');
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    }
  }, []);

  // Initial profile fetch on page mount.
  useEffect(() => {
    load();
  }, [load]);

  // Saves updated full name and optional PAN/Aadhaar KYC fields; clears raw PAN/Aadhaar inputs after save.
  const handleSaveProfile = async (e) => {
    e.preventDefault();
    setBusy(true);
    setFeedback({ type: '', text: '' });
    try {
      const updated = await updateProfile({
        fullName: fullName.trim(),
        panNumber: panNumber.trim().toUpperCase(),
        aadhaarNumber: aadhaarNumber.trim(),
      });
      setProfile(updated);
      setPanNumber('');
      setAadhaarNumber('');
      setFeedback({ type: 'success', text: 'Profile & KYC details updated successfully.' });
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    } finally {
      setBusy(false);
    }
  };

  // Requests a verification OTP sent to the proposed new email address.
  const handleSendEmailOtp = async () => {
    setBusy(true);
    setFeedback({ type: '', text: '' });
    try {
      const res = await requestEmailChangeOtp(newEmail.trim());
      setEmailOtpId(res.otpId);
      setFeedback({ type: 'success', text: res.message });
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    } finally {
      setBusy(false);
    }
  };

  // Verifies the email-change OTP and replaces the customer's verified email on the server.
  const handleConfirmEmail = async (e) => {
    e.preventDefault();
    setBusy(true);
    setFeedback({ type: '', text: '' });
    try {
      const updated = await confirmEmailChange({ otpId: emailOtpId, otpCode: emailOtpCode.trim() });
      setProfile(updated);
      setNewEmail('');
      setEmailOtpId(null);
      setEmailOtpCode('');
      setFeedback({ type: 'success', text: 'Email address updated and verified!' });
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    } finally {
      setBusy(false);
    }
  };

  // Requests a verification OTP sent to the proposed new mobile number.
  const handleSendMobileOtp = async () => {
    setBusy(true);
    setFeedback({ type: '', text: '' });
    try {
      const res = await requestMobileChangeOtp(newMobile.trim());
      setMobileOtpId(res.otpId);
      setFeedback({ type: 'success', text: res.message });
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    } finally {
      setBusy(false);
    }
  };

  // Verifies the mobile-change OTP and updates the customer's verified mobile number.
  const handleConfirmMobile = async (e) => {
    e.preventDefault();
    setBusy(true);
    setFeedback({ type: '', text: '' });
    try {
      const updated = await confirmMobileChange({ otpId: mobileOtpId, otpCode: mobileOtpCode.trim() });
      setProfile(updated);
      setNewMobile('');
      setMobileOtpId(null);
      setMobileOtpCode('');
      setFeedback({ type: 'success', text: 'Mobile number updated and verified!' });
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    } finally {
      setBusy(false);
    }
  };

  // Toggles the dev sandbox inbox to inspect recent simulated OTP messages.
  const handleToggleInbox = async () => {
    const next = !inboxOpen;
    setInboxOpen(next);
    if (next) {
      try {
        setInboxItems(await fetchSandboxInbox());
      } catch (err) {
        setFeedback({ type: 'error', text: err.message });
      }
    }
  };

  return (
    <AppShell
      title="Customer Profile & KYC"
      subtitle="Update personal info, PAN/Aadhaar KYC, and OTP-verified email & mobile number."
      onLoggedOut={onLoggedOut}
    >
      {feedback.text && (
        <div className={`alert ${feedback.type === 'error' ? 'alert-error' : 'alert-success'}`}>
          {feedback.text}
        </div>
      )}

      <div className="panel-header" style={{ marginBottom: '1rem' }}>
        <div className="badge-row">
          <span className="pill">Status: {profile?.accountStatus ?? '—'}</span>
          <span className="kyc-badge">PAN: {profile?.maskedPan || 'Not set'}</span>
          <span className="kyc-badge">Aadhaar: {profile?.maskedAadhaar || 'Not set'}</span>
        </div>
        <button type="button" className="btn-sm btn-link" onClick={handleToggleInbox}>
          {inboxOpen ? 'Hide Sandbox Inbox' : 'View Sandbox Inbox'}
        </button>
      </div>

      {inboxOpen && (
        <div className="panel-card" style={{ marginBottom: '1.25rem' }}>
          <div className="sandbox-inbox">
            {inboxItems.slice(0, 4).map((item) => (
              <div key={item.notificationId} className="sandbox-msg">
                <div className="sandbox-msg-title">[{item.channel}] {item.subject}</div>
                <div>{item.body}</div>
              </div>
            ))}
          </div>
        </div>
      )}

      <section className="dashboard-split">
        <div className="panel-card">
          <h2 className="section-title">Personal &amp; KYC Details</h2>
          <form onSubmit={handleSaveProfile}>
            <div className="field">
              <label htmlFor="profName">Full name</label>
              <input id="profName" type="text" maxLength={100} value={fullName} onChange={(e) => setFullName(e.target.value)} required />
            </div>

            <div className="field">
              <label htmlFor="profPan">Update PAN (optional — current: {profile?.maskedPan || 'Not set'})</label>
              <input id="profPan" type="text" maxLength={10} placeholder="ABCDE1234F" value={panNumber} onChange={(e) => setPanNumber(e.target.value.toUpperCase())} />
            </div>

            <div className="field">
              <label htmlFor="profAadhaar">Update Aadhaar (optional — current: {profile?.maskedAadhaar || 'Not set'})</label>
              <input id="profAadhaar" type="text" maxLength={12} placeholder="12-digit number (stored hashed)" value={aadhaarNumber} onChange={(e) => setAadhaarNumber(e.target.value)} />
              <div className="field-hint">Only the SHA-256 hash and last 4 digits are stored.</div>
            </div>

            <button type="submit" className="btn btn-primary" disabled={busy}>
              {busy ? 'Saving...' : 'Save Profile & KYC'}
            </button>
          </form>
        </div>

        <div style={{ display: 'grid', gap: '1.25rem' }}>
          <div className="panel-card">
            <h2 className="section-title">Update Email (OTP Required)</h2>
            <p className="muted-text" style={{ marginBottom: '0.75rem' }}>
              Current: <strong>{profile?.email}</strong> ({profile?.emailVerified ? 'Verified' : 'Unverified'})
            </p>
            <div className="field">
              <input type="email" placeholder="New email address" value={newEmail} onChange={(e) => setNewEmail(e.target.value)} />
            </div>
            <div className="otp-actions-row">
              <button type="button" className="btn-sm btn-ok" disabled={busy || !newEmail.trim()} onClick={handleSendEmailOtp}>
                Send OTP to New Email
              </button>
            </div>
            {emailOtpId && (
              <form onSubmit={handleConfirmEmail} className="otp-verify-row">
                <input type="text" maxLength={6} placeholder="6-digit OTP" value={emailOtpCode} onChange={(e) => setEmailOtpCode(e.target.value)} required />
                <button type="submit" className="btn-sm btn-primary-sm" disabled={busy || emailOtpCode.length !== 6}>Verify</button>
              </form>
            )}
          </div>

          <div className="panel-card">
            <h2 className="section-title">Update Mobile Number (OTP Required)</h2>
            <p className="muted-text" style={{ marginBottom: '0.75rem' }}>
              Current: <strong>{profile?.mobileNumber || 'Not set'}</strong> ({profile?.mobileVerified ? 'Verified' : 'Unverified'})
            </p>
            <div className="field">
              <input type="tel" placeholder="New 10–15 digit mobile number" value={newMobile} onChange={(e) => setNewMobile(e.target.value)} />
            </div>
            <div className="otp-actions-row">
              <button type="button" className="btn-sm btn-ok" disabled={busy || !newMobile.trim()} onClick={handleSendMobileOtp}>
                Send OTP to New Mobile
              </button>
            </div>
            {mobileOtpId && (
              <form onSubmit={handleConfirmMobile} className="otp-verify-row">
                <input type="text" maxLength={6} placeholder="6-digit OTP" value={mobileOtpCode} onChange={(e) => setMobileOtpCode(e.target.value)} required />
                <button type="submit" className="btn-sm btn-primary-sm" disabled={busy || mobileOtpCode.length !== 6}>Verify</button>
              </form>
            )}
          </div>
        </div>
      </section>
    </AppShell>
  );
}
