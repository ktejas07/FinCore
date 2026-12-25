/**
 * 3-Step Bank Account Onboarding Wizard (OpenAccountWizard.jsx)
 *
 * 1. Previous Flow:
 *    Mounted inside the right column of `DashboardPage.jsx`, receiving `accountTypes`, `branches`,
 *    `onCreated`, and `onError` props once the dashboard loads catalog data.
 *
 * 2. Current Responsibility:
 *    Guides the customer through opening a new bank account using local `useState`:
 *    - Step 1: Account type, home branch, and initial simulated deposit (auto-fills minimum balance).
 *    - Step 2: PAN, date of birth, occupation, and mandatory KYC OTP verification (+ sandbox inbox
 *      preview for local dev/testing). Step 3 stays disabled until `otpVerified` is true.
 *    - Step 3: Mode of operation, nominee details, and terms acceptance checkbox.
 *    Notice how sensitive OTP verification gates progression to reduce unauthorized account creation.
 *
 * 3. Next Flow:
 *    Calls `otpApi` -> `POST /api/otp/kyc/send`, `POST /api/otp/kyc/verify`,
 *    `GET /api/otp/sandbox-inbox`, and `accountApi.openBankAccount()` -> `POST /api/accounts`
 *    (via Vite `/api` proxy -> Spring Boot `OtpController` and `AccountController`).
 *    On success, resets the form and invokes `onCreated(created)` so `DashboardPage` refreshes accounts.
 */
import { useState } from 'react';
import { openBankAccount } from '../api/accountApi';
import { fetchSandboxInbox, sendKycOtp, verifyKycOtp } from '../api/otpApi';

const OCCUPATIONS = [
  { value: 'SALARIED', label: 'Salaried' },
  { value: 'SELF_EMPLOYED', label: 'Self-Employed / Professional' },
  { value: 'BUSINESS', label: 'Business Owner' },
  { value: 'STUDENT', label: 'Student' },
  { value: 'RETIRED', label: 'Retired' },
];

const RELATIONS = ['SPOUSE', 'PARENT', 'CHILD', 'SIBLING', 'OTHER'];

// Formats numbers as Indian Rupees (INR) for minimum balance hints and option labels.
function formatInr(amount) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    minimumFractionDigits: 2,
  }).format(amount ?? 0);
}

export default function OpenAccountWizard({ accountTypes, branches, onCreated, onError }) {
  const [step, setStep] = useState(1);
  const [submitting, setSubmitting] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [form, setForm] = useState({
    typeCode: 'SAVINGS',
    branchCode: 'BR1001',
    initialDeposit: '1000',
    panNumber: '',
    dateOfBirth: '',
    occupation: 'SALARIED',
    modeOfOperation: 'SINGLE',
    nomineeName: '',
    nomineeRelation: 'PARENT',
    termsAccepted: false,
  });

  // OTP state
  const [otpId, setOtpId] = useState(null);
  const [otpCode, setOtpCode] = useState('');
  const [otpVerified, setOtpVerified] = useState(false);
  const [otpStatus, setOtpStatus] = useState('');
  const [otpBusy, setOtpBusy] = useState(false);
  const [inboxOpen, setInboxOpen] = useState(false);
  const [inboxItems, setInboxItems] = useState([]);

  const selectedType = accountTypes.find((t) => t.typeCode === form.typeCode);
  const selectedBranch = branches.find((b) => b.branchCode === form.branchCode);

  // Generic field setter that updates a single key in the wizard form state.
  const updateField = (name, value) => {
    setForm((prev) => ({ ...prev, [name]: value }));
  };

  // Updates the selected account type and pre-fills the minimum required opening deposit.
  const handleTypeChange = (nextType) => {
    const match = accountTypes.find((t) => t.typeCode === nextType);
    setForm((prev) => ({
      ...prev,
      typeCode: nextType,
      initialDeposit: match ? String(match.minimumBalance) : prev.initialDeposit,
    }));
  };

  // Requests a new KYC OTP for step 2 and refreshes the sandbox inbox if it is open.
  const handleSendOtp = async () => {
    onError('');
    setOtpBusy(true);
    setOtpVerified(false);
    try {
      const res = await sendKycOtp();
      setOtpId(res.otpId);
      setOtpStatus(res.message);
      if (inboxOpen) {
        const items = await fetchSandboxInbox();
        setInboxItems(items);
      }
    } catch (err) {
      onError(err.message);
    } finally {
      setOtpBusy(false);
    }
  };

  // Verifies the entered 6-digit KYC OTP; unlocks the "Continue to Nominee" button on success.
  const handleVerifyOtp = async () => {
    if (!otpId) return;
    onError('');
    setOtpBusy(true);
    try {
      const res = await verifyKycOtp(otpId, otpCode.trim());
      setOtpVerified(res.verified);
      setOtpStatus(res.message);
    } catch (err) {
      onError(err.message);
    } finally {
      setOtpBusy(false);
    }
  };

  // Toggles the local sandbox inbox drawer and fetches recent simulated OTP messages when opened.
  const handleToggleInbox = async () => {
    const next = !inboxOpen;
    setInboxOpen(next);
    if (next) {
      try {
        const items = await fetchSandboxInbox();
        setInboxItems(items);
      } catch (err) {
        onError(err.message);
      }
    }
  };

  // Submits the completed 3-step form (including verified kycOtpId) to POST /api/accounts.
  // Resets wizard and OTP state on success, or displays backend fieldErrors on failure.
  const handleSubmit = async (e) => {
    e.preventDefault();
    setFieldErrors({});
    onError('');
    setSubmitting(true);

    try {
      const created = await openBankAccount({
        ...form,
        kycOtpId: otpId,
        panNumber: form.panNumber.trim().toUpperCase(),
        nomineeName: form.nomineeName.trim(),
        initialDeposit: Number(form.initialDeposit),
      });
      setStep(1);
      setOtpId(null);
      setOtpCode('');
      setOtpVerified(false);
      setOtpStatus('');
      setInboxOpen(false);
      setForm((prev) => ({
        ...prev,
        panNumber: '',
        dateOfBirth: '',
        nomineeName: '',
        termsAccepted: false,
      }));
      onCreated(created);
    } catch (err) {
      setFieldErrors(err.validationErrors || {});
      onError(err.message || 'Could not open account. Please check all fields.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="panel-card">
      <div className="wizard-header">
        <h2 className="section-title" style={{ marginBottom: 0 }}>
          Open New Account
        </h2>
        <span className="step-pill">Step {step} of 3</span>
      </div>

      <div className="wizard-steps">
        <span className={step === 1 ? 'active' : ''}>1. Account &amp; Branch</span>
        <span className={step === 2 ? 'active' : ''}>2. KYC &amp; OTP</span>
        <span className={step === 3 ? 'active' : ''}>3. Nominee &amp; Confirm</span>
      </div>

      <form onSubmit={handleSubmit} noValidate>
        {step === 1 && (
          <>
            <div className="field">
              <label htmlFor="typeCode">Account Type</label>
              <select
                id="typeCode"
                className="select-input"
                value={form.typeCode}
                onChange={(e) => handleTypeChange(e.target.value)}
              >
                {accountTypes.map((t) => (
                  <option key={t.typeCode} value={t.typeCode}>
                    {t.displayName} (Min {formatInr(t.minimumBalance)})
                  </option>
                ))}
              </select>
              {selectedType && (
                <div className="field-hint">
                  Interest: {selectedType.interestRate}% p.a. &bull; Daily Limit:{' '}
                  {form.typeCode === 'CURRENT' ? '₹5,00,000' : '₹1,00,000'}
                </div>
              )}
              <div className="field-error">{fieldErrors.typeCode || ''}</div>
            </div>

            <div className="field">
              <label htmlFor="branchCode">Home Branch</label>
              <select
                id="branchCode"
                className="select-input"
                value={form.branchCode}
                onChange={(e) => updateField('branchCode', e.target.value)}
              >
                {branches.map((b) => (
                  <option key={b.branchCode} value={b.branchCode}>
                    {b.branchName} — {b.city} ({b.ifscCode})
                  </option>
                ))}
              </select>
              {selectedBranch && (
                <div className="field-hint">
                  IFSC: {selectedBranch.ifscCode} &bull; {selectedBranch.city}, {selectedBranch.state}
                </div>
              )}
              <div className="field-error">{fieldErrors.branchCode || ''}</div>
            </div>

            <div className="field">
              <label htmlFor="initialDeposit">Initial Simulated Deposit (INR)</label>
              <input
                id="initialDeposit"
                type="number"
                step="0.01"
                min="0"
                value={form.initialDeposit}
                onChange={(e) => updateField('initialDeposit', e.target.value)}
                required
              />
              <div className="field-error">{fieldErrors.initialDeposit || ''}</div>
            </div>

            <button type="button" className="btn btn-primary" onClick={() => setStep(2)}>
              Continue to KYC &amp; OTP
            </button>
          </>
        )}

        {step === 2 && (
          <>
            <div className="field">
              <label htmlFor="panNumber">PAN Number (Simulated KYC)</label>
              <input
                id="panNumber"
                type="text"
                maxLength={10}
                placeholder="ABCDE1234F"
                value={form.panNumber}
                onChange={(e) => updateField('panNumber', e.target.value.toUpperCase())}
                required
              />
              <div className="field-error">{fieldErrors.panNumber || ''}</div>
            </div>

            <div className="field">
              <label htmlFor="dateOfBirth">Date of Birth (18+ required)</label>
              <input
                id="dateOfBirth"
                type="date"
                value={form.dateOfBirth}
                onChange={(e) => updateField('dateOfBirth', e.target.value)}
                required
              />
              <div className="field-error">{fieldErrors.dateOfBirth || ''}</div>
            </div>

            <div className="field">
              <label htmlFor="occupation">Occupation</label>
              <select
                id="occupation"
                className="select-input"
                value={form.occupation}
                onChange={(e) => updateField('occupation', e.target.value)}
              >
                {OCCUPATIONS.map((o) => (
                  <option key={o.value} value={o.value}>
                    {o.label}
                  </option>
                ))}
              </select>
              <div className="field-error">{fieldErrors.occupation || ''}</div>
            </div>

            <div className="otp-box">
              <div className="otp-box-header">
                <strong>OTP KYC Verification</strong>
                {otpVerified && <span className="kyc-verified-pill">Verified</span>}
              </div>

              <div className="otp-actions-row">
                <button
                  type="button"
                  className="btn-sm btn-ok"
                  onClick={handleSendOtp}
                  disabled={otpBusy}
                >
                  {otpId ? 'Resend OTP' : 'Send KYC OTP'}
                </button>
                <button type="button" className="btn-sm btn-link" onClick={handleToggleInbox}>
                  {inboxOpen ? 'Hide Sandbox Inbox' : 'View Sandbox Inbox'}
                </button>
              </div>

              {otpStatus && <div className="field-hint">{otpStatus}</div>}

              {otpId && !otpVerified && (
                <div className="otp-verify-row">
                  <input
                    type="text"
                    maxLength={6}
                    placeholder="6-digit OTP"
                    value={otpCode}
                    onChange={(e) => setOtpCode(e.target.value)}
                  />
                  <button
                    type="button"
                    className="btn-sm btn-primary-sm"
                    onClick={handleVerifyOtp}
                    disabled={otpBusy || otpCode.trim().length !== 6}
                  >
                    Verify
                  </button>
                </div>
              )}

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
            </div>

            <div className="wizard-nav">
              <button type="button" className="btn-secondary" onClick={() => setStep(1)}>
                Back
              </button>
              <button
                type="button"
                className="btn btn-primary"
                disabled={!otpVerified}
                onClick={() => setStep(3)}
              >
                Continue to Nominee
              </button>
            </div>
          </>
        )}

        {step === 3 && (
          <>
            <div className="field">
              <label htmlFor="modeOfOperation">Mode of Operation</label>
              <select
                id="modeOfOperation"
                className="select-input"
                value={form.modeOfOperation}
                onChange={(e) => updateField('modeOfOperation', e.target.value)}
              >
                <option value="SINGLE">Single</option>
                <option value="JOINT">Joint</option>
                <option value="EITHER_OR_SURVIVOR">Either or Survivor</option>
              </select>
              <div className="field-error">{fieldErrors.modeOfOperation || ''}</div>
            </div>

            <div className="field">
              <label htmlFor="nomineeName">Nominee Full Name</label>
              <input
                id="nomineeName"
                type="text"
                maxLength={100}
                placeholder="Priya Sharma"
                value={form.nomineeName}
                onChange={(e) => updateField('nomineeName', e.target.value)}
                required
              />
              <div className="field-error">{fieldErrors.nomineeName || ''}</div>
            </div>

            <div className="field">
              <label htmlFor="nomineeRelation">Nominee Relationship</label>
              <select
                id="nomineeRelation"
                className="select-input"
                value={form.nomineeRelation}
                onChange={(e) => updateField('nomineeRelation', e.target.value)}
              >
                {RELATIONS.map((rel) => (
                  <option key={rel} value={rel}>
                    {rel}
                  </option>
                ))}
              </select>
              <div className="field-error">{fieldErrors.nomineeRelation || ''}</div>
            </div>

            <div className="checkbox-field">
              <input
                id="termsAccepted"
                type="checkbox"
                checked={form.termsAccepted}
                onChange={(e) => updateField('termsAccepted', e.target.checked)}
              />
              <label htmlFor="termsAccepted">
                I declare that the simulated KYC &amp; nominee details are accurate and accept
                FinCore account terms.
              </label>
            </div>
            <div className="field-error">{fieldErrors.termsAccepted || ''}</div>

            <div className="wizard-nav">
              <button type="button" className="btn-secondary" onClick={() => setStep(2)}>
                Back
              </button>
              <button type="submit" className="btn btn-primary" disabled={submitting}>
                {submitting ? 'Opening Account...' : 'Submit & Open Account'}
              </button>
            </div>
          </>
        )}
      </form>
    </div>
  );
}
