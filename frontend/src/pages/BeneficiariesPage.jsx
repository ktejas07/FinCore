/**
 * Beneficiary (Payee) Management Page (BeneficiariesPage.jsx)
 *
 * 1. Previous Flow:
 *    Rendered by `App.jsx` at protected route `/beneficiaries` (via `AppShell` sidebar link or
 *    `DashboardPage` quick shortcut). Receives `onLoggedOut` callback prop.
 *
 * 2. Current Responsibility:
 *    Lists saved internal (FinCore) and external bank payees with effective transfer limits and
 *    24-hour cooling-off indicators, plus a form to register new payees.
 *    Hooks: `useState` for form/confirm/modal state, `useCallback` for `loadList`, `useEffect` for
 *    initial fetch, and `useNavigate` to redirect to `/login` on 401.
 *    Security: new payees start in `PENDING_OTP` status, require 6-digit OTP verification to
 *    activate, and receive a capped cooling-off limit for the first 24 hours.
 *
 * 3. Next Flow:
 *    Calls `beneficiaryApi` and `otpApi` -> Vite `/api` proxy -> Spring Boot:
 *    - `GET /api/beneficiaries`, `POST /api/beneficiaries`, `POST /api/beneficiaries/{id}/confirm`,
 *      `PATCH /api/beneficiaries/{id}/activate`, `PATCH /api/beneficiaries/{id}/deactivate`,
 *      `DELETE /api/beneficiaries/{id}`, `GET /api/beneficiaries/{id}/history` (`BeneficiaryController`)
 *    - `POST /api/otp/beneficiary/send`, `GET /api/otp/sandbox-inbox` (`OtpController`)
 */
import { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import AppShell from '../components/AppShell';
import {
  activateBeneficiary,
  addBeneficiary,
  confirmBeneficiary,
  deactivateBeneficiary,
  deleteBeneficiary,
  fetchBeneficiaries,
  fetchBeneficiaryHistory,
} from '../api/beneficiaryApi';
import { fetchSandboxInbox, sendBeneficiaryOtp } from '../api/otpApi';

// Formats transfer and cooling-off limits as Indian Rupees (INR).
function formatInr(amount) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    minimumFractionDigits: 2,
  }).format(amount ?? 0);
}

export default function BeneficiariesPage({ onLoggedOut }) {
  const navigate = useNavigate();
  const [list, setList] = useState([]);
  const [feedback, setFeedback] = useState({ type: '', text: '' });
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);

  const [form, setForm] = useState({
    beneficiaryType: 'INTERNAL',
    beneficiaryName: '',
    nickname: '',
    accountNumber: '',
    confirmAccountNumber: '',
    ifscCode: '',
    bankName: '',
    dailyTransferLimit: '100000',
  });

  const [confirming, setConfirming] = useState(null);
  const [inboxOpen, setInboxOpen] = useState(false);
  const [inboxItems, setInboxItems] = useState([]);
  const [historyModal, setHistoryModal] = useState(null);

  // Fetches all saved beneficiaries; notifies App.jsx and redirects to /login on 401.
  const loadList = useCallback(async () => {
    try {
      setList(await fetchBeneficiaries());
    } catch (err) {
      if (err.status === 401) {
        onLoggedOut?.();
        navigate('/login', { replace: true });
      } else {
        setFeedback({ type: 'error', text: err.message });
      }
    }
  }, [navigate, onLoggedOut]);

  // Loads saved payees when the page first renders.
  useEffect(() => {
    loadList();
  }, [loadList]);

  // Registers a new payee (in PENDING_OTP state) and opens the inline OTP confirmation input.
  const handleAdd = async (e) => {
    e.preventDefault();
    setFeedback({ type: '', text: '' });
    setFieldErrors({});
    setSubmitting(true);
    try {
      const created = await addBeneficiary({
        ...form,
        ifscCode: form.beneficiaryType === 'EXTERNAL' ? form.ifscCode.trim().toUpperCase() : '',
        bankName: form.beneficiaryType === 'EXTERNAL' ? form.bankName.trim() : '',
        dailyTransferLimit: Number(form.dailyTransferLimit),
      });
      setConfirming({ id: created.beneficiaryId, otpId: created.pendingOtpId, otpCode: '' });
      setFeedback({
        type: 'success',
        text: `Beneficiary "${created.beneficiaryName}" added. Enter the OTP sent via Email/SMS to activate.`,
      });
      setForm({
        beneficiaryType: form.beneficiaryType,
        beneficiaryName: '',
        nickname: '',
        accountNumber: '',
        confirmAccountNumber: '',
        ifscCode: '',
        bankName: '',
        dailyTransferLimit: '100000',
      });
      await loadList();
    } catch (err) {
      setFieldErrors(err.validationErrors || {});
      setFeedback({ type: 'error', text: err.message });
    } finally {
      setSubmitting(false);
    }
  };

  // Verifies the OTP for a pending payee, activating it with its 24h cooling-off limit.
  const handleConfirm = async () => {
    if (!confirming) return;
    setFeedback({ type: '', text: '' });
    try {
      const updated = await confirmBeneficiary(confirming.id, {
        otpId: confirming.otpId,
        otpCode: confirming.otpCode.trim(),
      });
      setConfirming(null);
      setInboxOpen(false);
      setFeedback({
        type: 'success',
        text: `${updated.beneficiaryName} verified & ACTIVE! 24h cooling-off limit: ${formatInr(updated.coolingLimit)}.`,
      });
      await loadList();
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    }
  };

  // Requests a fresh beneficiary-activation OTP and resets the inline confirmation box.
  const handleResendOtp = async (beneficiaryId) => {
    try {
      const res = await sendBeneficiaryOtp();
      setConfirming({ id: beneficiaryId, otpId: res.otpId, otpCode: '' });
      setFeedback({ type: 'success', text: res.message });
      if (inboxOpen) setInboxItems(await fetchSandboxInbox());
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    }
  };

  // Toggles the sandbox inbox panel to inspect simulated SMS/Email OTP messages.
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

  // Shared helper for single-click activate, deactivate, and delete actions with list refresh.
  const handleSimpleAction = async (fn, id, successMsg) => {
    try {
      await fn(id);
      setFeedback({ type: 'success', text: successMsg });
      await loadList();
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    }
  };

  // Loads and opens the audit history modal for a chosen beneficiary.
  const handleOpenHistory = async (b) => {
    try {
      setHistoryModal({ name: b.beneficiaryName, items: await fetchBeneficiaryHistory(b.beneficiaryId) });
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    }
  };

  return (
    <AppShell
      title="Beneficiary Management"
      subtitle="Add OTP-verified internal FinCore or external bank payees with 24-hour cooling-off limits."
      onLoggedOut={onLoggedOut}
    >
      {feedback.text && (
        <div className={`alert ${feedback.type === 'error' ? 'alert-error' : 'alert-success'}`}>
          {feedback.text}
        </div>
      )}

      <div className="panel-header" style={{ marginBottom: '1rem' }}>
        <span className="pill">{list.length} Saved Payees</span>
        <button type="button" className="btn-sm btn-link" onClick={handleToggleInbox}>
          {inboxOpen ? 'Hide Sandbox Inbox' : 'View Sandbox Inbox'}
        </button>
      </div>

      {inboxOpen && (
        <div className="panel-card" style={{ marginBottom: '1.25rem' }}>
          <h2 className="section-title">Sandbox SMS/Email Inbox</h2>
          <div className="sandbox-inbox">
            {inboxItems.length === 0 ? (
              <div className="muted-text">No sandbox messages yet.</div>
            ) : (
              inboxItems.slice(0, 5).map((item) => (
                <div key={item.notificationId} className="sandbox-msg">
                  <div className="sandbox-msg-title">[{item.channel}] {item.subject}</div>
                  <div>{item.body}</div>
                </div>
              ))
            )}
          </div>
        </div>
      )}

      <section className="dashboard-split">
        <div className="panel-card">
          <h2 className="section-title">Saved Payees</h2>
          {list.length === 0 ? (
            <div className="empty-state">
              <strong>No beneficiaries yet</strong>
              <p className="muted-text">Register an internal FinCore or external bank payee on the right.</p>
            </div>
          ) : (
            <div className="account-list">
              {list.map((b) => (
                <article key={b.beneficiaryId} className="bank-card">
                  <div className="bank-card-top">
                    <div>
                      <div className="bank-card-type">
                        {b.beneficiaryName} {b.nickname ? `(${b.nickname})` : ''}
                      </div>
                      <div className="muted-text">
                        {b.bankName} &bull; A/C: {b.maskedAccountNumber} &bull; IFSC: {b.ifscCode}
                      </div>
                    </div>
                    <div className="badge-row">
                      <span className="kyc-badge">{b.beneficiaryType}</span>
                      <span className={`status-badge status-${b.status.toLowerCase()}`}>{b.status}</span>
                    </div>
                  </div>

                  <div className="bank-card-meta">
                    <span>Effective Limit: <strong>{formatInr(b.effectiveLimitNow)}</strong></span>
                    <span>Daily Max: {formatInr(b.dailyTransferLimit)}</span>
                    {b.inCoolingOff && (
                      <span className="cooling-pill">
                        Cooling-off until {new Date(b.coolingOffEndsAt).toLocaleString()}
                      </span>
                    )}
                  </div>

                  {b.status === 'PENDING_OTP' && confirming?.id === b.beneficiaryId && (
                    <div className="otp-verify-row">
                      <input
                        type="text"
                        maxLength={6}
                        placeholder="6-digit OTP"
                        value={confirming.otpCode}
                        onChange={(e) => setConfirming({ ...confirming, otpCode: e.target.value })}
                      />
                      <button
                        type="button"
                        className="btn-sm btn-primary-sm"
                        disabled={confirming.otpCode.trim().length !== 6}
                        onClick={handleConfirm}
                      >
                        Verify &amp; Activate
                      </button>
                    </div>
                  )}

                  <div className="account-actions">
                    {b.status === 'PENDING_OTP' && (
                      <>
                        <button
                          type="button"
                          className="btn-sm btn-ok"
                          onClick={() => setConfirming({ id: b.beneficiaryId, otpId: b.pendingOtpId, otpCode: '' })}
                        >
                          Enter OTP
                        </button>
                        <button type="button" className="btn-sm btn-link" onClick={() => handleResendOtp(b.beneficiaryId)}>
                          Resend OTP
                        </button>
                      </>
                    )}
                    {b.status === 'ACTIVE' && (
                      <button
                        type="button"
                        className="btn-sm btn-warn"
                        onClick={() => handleSimpleAction(deactivateBeneficiary, b.beneficiaryId, 'Beneficiary deactivated.')}
                      >
                        Deactivate
                      </button>
                    )}
                    {b.status === 'INACTIVE' && (
                      <button
                        type="button"
                        className="btn-sm btn-ok"
                        onClick={() => handleSimpleAction(activateBeneficiary, b.beneficiaryId, 'Beneficiary re-activated.')}
                      >
                        Activate
                      </button>
                    )}
                    <button type="button" className="btn-sm btn-link" onClick={() => handleOpenHistory(b)}>
                      History
                    </button>
                    <button
                      type="button"
                      className="btn-sm btn-danger"
                      onClick={() => handleSimpleAction(deleteBeneficiary, b.beneficiaryId, 'Beneficiary removed.')}
                    >
                      Remove
                    </button>
                  </div>
                </article>
              ))}
            </div>
          )}
        </div>

        <div className="panel-card">
          <h2 className="section-title">Add New Beneficiary</h2>
          <form onSubmit={handleAdd} noValidate>
            <div className="field">
              <label htmlFor="beneficiaryType">Beneficiary Type</label>
              <select
                id="beneficiaryType"
                className="select-input"
                value={form.beneficiaryType}
                onChange={(e) => setForm({ ...form, beneficiaryType: e.target.value })}
              >
                <option value="INTERNAL">Internal (FinCore Bank)</option>
                <option value="EXTERNAL">External (Other Bank — NEFT/IMPS/RTGS)</option>
              </select>
            </div>

            <div className="field">
              <label htmlFor="beneficiaryName">Beneficiary Full Name</label>
              <input
                id="beneficiaryName"
                type="text"
                value={form.beneficiaryName}
                onChange={(e) => setForm({ ...form, beneficiaryName: e.target.value })}
                required
              />
              <div className="field-error">{fieldErrors.beneficiaryName || ''}</div>
            </div>

            <div className="field">
              <label htmlFor="nickname">Nickname (optional)</label>
              <input
                id="nickname"
                type="text"
                value={form.nickname}
                onChange={(e) => setForm({ ...form, nickname: e.target.value })}
                placeholder="e.g. Home Rent"
              />
            </div>

            <div className="field">
              <label htmlFor="acctNo">Account Number</label>
              <input
                id="acctNo"
                type="text"
                value={form.accountNumber}
                onChange={(e) => setForm({ ...form, accountNumber: e.target.value })}
                placeholder="9–20 digits"
                required
              />
              <div className="field-error">{fieldErrors.accountNumber || ''}</div>
            </div>

            <div className="field">
              <label htmlFor="confirmAcctNo">Confirm Account Number</label>
              <input
                id="confirmAcctNo"
                type="text"
                value={form.confirmAccountNumber}
                onChange={(e) => setForm({ ...form, confirmAccountNumber: e.target.value })}
                placeholder="Re-enter account number"
                required
              />
              <div className="field-error">{fieldErrors.confirmAccountNumber || ''}</div>
            </div>

            {form.beneficiaryType === 'EXTERNAL' && (
              <>
                <div className="field">
                  <label htmlFor="ifscCode">IFSC Code</label>
                  <input
                    id="ifscCode"
                    type="text"
                    maxLength={11}
                    value={form.ifscCode}
                    onChange={(e) => setForm({ ...form, ifscCode: e.target.value.toUpperCase() })}
                    placeholder="HDFC0001234"
                    required
                  />
                  <div className="field-error">{fieldErrors.ifscCode || ''}</div>
                </div>
                <div className="field">
                  <label htmlFor="bankName">Bank Name</label>
                  <input
                    id="bankName"
                    type="text"
                    value={form.bankName}
                    onChange={(e) => setForm({ ...form, bankName: e.target.value })}
                    placeholder="HDFC Bank"
                    required
                  />
                  <div className="field-error">{fieldErrors.bankName || ''}</div>
                </div>
              </>
            )}

            <div className="field">
              <label htmlFor="dailyLimit">Daily Transfer Limit (INR)</label>
              <input
                id="dailyLimit"
                type="number"
                step="0.01"
                min="100"
                max="1000000"
                value={form.dailyTransferLimit}
                onChange={(e) => setForm({ ...form, dailyTransferLimit: e.target.value })}
              />
              <div className="field-hint">New beneficiaries are capped at ₹50,000 for the first 24 hours.</div>
            </div>

            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? 'Adding...' : 'Add & Send OTP'}
            </button>
          </form>
        </div>
      </section>

      {historyModal && (
        <div className="modal-backdrop" onClick={() => setHistoryModal(null)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <h3 className="section-title">Audit History — {historyModal.name}</h3>
            <div className="timeline-list">
              {historyModal.items.map((h) => (
                <div key={h.auditId} className="timeline-item">
                  <strong>{h.action}</strong> ({h.oldStatus || 'NEW'} &rarr; {h.newStatus})
                  <div className="muted-text">{h.details}</div>
                  <div className="field-hint">{new Date(h.performedAt).toLocaleString()}</div>
                </div>
              ))}
            </div>
            <button
              type="button"
              className="btn-secondary"
              style={{ marginTop: '1rem', width: '100%' }}
              onClick={() => setHistoryModal(null)}
            >
              Close
            </button>
          </div>
        </div>
      )}
    </AppShell>
  );
}
