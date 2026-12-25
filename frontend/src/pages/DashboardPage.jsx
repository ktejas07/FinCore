/**
 * Accounts & Overview Dashboard Page (DashboardPage.jsx)
 *
 * 1. Previous Flow:
 *    Rendered by `App.jsx` at protected route `/dashboard` after login/OTP sign-in, session
 *    bootstrap, or clicking "Accounts & Overview" in `AppShell`. Receives `onLoggedOut`.
 *
 * 2. Current Responsibility:
 *    Displays portfolio KPIs, the customer's bank account cards, account lifecycle modals
 *    (freeze, OTP-protected unfreeze, status timeline), and the `OpenAccountWizard`.
 *    Hooks: `useState` for data/modals/masking, `useCallback` for memoized `loadData`, `useEffect`
 *    to load initial data in parallel with `Promise.all`, and `useNavigate` to redirect on 401.
 *    Security patterns:
 *    - Account numbers are masked by default (`maskAcctNo`) with a per-account reveal toggle
 *      (`revealedIds`) to prevent shoulder-surfing on shared screens.
 *    - Lifting a customer freeze requires OTP verification; compliance holds hide self-service
 *      unfreeze/close buttons.
 *    - A 401 response after auto-refresh failure clears the in-memory JWT and returns to `/login`.
 *
 * 3. Next Flow:
 *    Calls Vite `/api` proxy -> Spring Boot:
 *    - `GET /api/auth/me` (`CurrentUserController`)
 *    - `GET /api/accounts`, `GET /api/accounts/types`, `GET /api/accounts/branches`,
 *      `PATCH /api/accounts/{id}/freeze`, `PATCH /api/accounts/{id}/unfreeze`,
 *      `POST /api/accounts/{id}/close`, `GET /api/accounts/{id}/history` (`AccountController`)
 *    - `POST /api/otp/unfreeze/send`, `GET /api/otp/sandbox-inbox` (`OtpController`)
 *    - Quick links navigate to `/beneficiaries`, `/notifications`, or `/security`.
 */
import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AppShell from '../components/AppShell';
import OpenAccountWizard from '../components/OpenAccountWizard';
import { clearSession, fetchCurrentUser } from '../api/authApi';
import {
  closeBankAccount,
  fetchAccountHistory,
  fetchAccountTypes,
  fetchBranches,
  fetchMyAccounts,
  freezeBankAccount,
  unfreezeBankAccount,
} from '../api/accountApi';
import { fetchSandboxInbox, sendUnfreezeOtp } from '../api/otpApi';

const FREEZE_REASON_CODES = [
  { value: 'LOST_DEVICE', label: 'Lost / Stolen Phone' },
  { value: 'SUSPECTED_FRAUD', label: 'Suspected Fraud / Unauthorized Activity' },
  { value: 'CUSTOMER_REQUEST', label: 'Temporary Personal Pause' },
];

// Formats monetary amounts as Indian Rupees (INR) for KPI cards and account balances.
function formatInr(amount) {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    minimumFractionDigits: 2,
  }).format(amount ?? 0);
}

// Masks all digits except the last 4 so full account numbers stay hidden until explicitly revealed.
function maskAcctNo(num) {
  if (!num || num.length <= 4) return '••••';
  return '•••• •••• ' + num.slice(-4);
}

export default function DashboardPage({ onLoggedOut }) {
  const navigate = useNavigate();
  const [user, setUser] = useState(null);
  const [summary, setSummary] = useState(null);
  const [accountTypes, setAccountTypes] = useState([]);
  const [branches, setBranches] = useState([]);
  const [feedback, setFeedback] = useState({ type: '', text: '' });
  const [revealedIds, setRevealedIds] = useState({});

  const [freezeModal, setFreezeModal] = useState(null);
  const [unfreezeModal, setUnfreezeModal] = useState(null);
  const [historyModal, setHistoryModal] = useState(null);
  const [modalBusy, setModalBusy] = useState(false);

  // Loads user info, account summary, account types, and branch list concurrently via Promise.all.
  // Memoized with useCallback so it can safely be used in useEffect and after account mutations.
  const loadData = useCallback(async () => {
    try {
      const [me, acctSummary, types, branchList] = await Promise.all([
        fetchCurrentUser(),
        fetchMyAccounts(),
        fetchAccountTypes(),
        fetchBranches(),
      ]);
      setUser(me);
      setSummary(acctSummary);
      setAccountTypes(types);
      setBranches(branchList);
    } catch (err) {
      if (err.status === 401) {
        clearSession();
        onLoggedOut?.();
        navigate('/login', { replace: true });
      } else {
        setFeedback({ type: 'error', text: err.message || 'Failed to load dashboard.' });
      }
    }
  }, [navigate, onLoggedOut]);

  // Initial fetch when the dashboard mounts (or if loadData changes).
  useEffect(() => {
    loadData();
  }, [loadData]);

  // Toggles masked vs. full account number display for a single account card.
  const toggleReveal = (id) => {
    setRevealedIds((prev) => ({ ...prev, [id]: !prev[id] }));
  };

  // Copies values like IFSC codes to the clipboard and shows a confirmation banner.
  const copyText = (text, label) => {
    navigator.clipboard?.writeText(text);
    setFeedback({ type: 'success', text: `${label} copied to clipboard.` });
  };

  // Closes an eligible account directly from the dashboard and reloads the summary.
  const handleClose = async (accountId) => {
    setFeedback({ type: '', text: '' });
    try {
      const updated = await closeBankAccount(accountId, 'Customer requested closure from dashboard');
      setFeedback({ type: 'success', text: `Account ${updated.accountNumber} is now ${updated.status}.` });
      await loadData();
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    }
  };

  // Submits a DEBIT_FREEZE or TOTAL_FREEZE request for the selected account modal.
  const handleSubmitFreeze = async (e) => {
    e.preventDefault();
    if (!freezeModal) return;
    setModalBusy(true);
    setFeedback({ type: '', text: '' });
    try {
      const updated = await freezeBankAccount(freezeModal.account.accountId, {
        freezeType: freezeModal.freezeType,
        reasonCode: freezeModal.reasonCode,
        reason: freezeModal.reason.trim(),
      });
      setFreezeModal(null);
      setFeedback({
        type: 'success',
        text: `Account ${updated.accountNumber} placed under ${updated.freezeType} (${updated.freezeReasonCode}).`,
      });
      await loadData();
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    } finally {
      setModalBusy(false);
    }
  };

  // Requests an OTP required to lift a freeze and refreshes the modal's sandbox inbox if open.
  const handleSendUnfreezeOtp = async () => {
    if (!unfreezeModal) return;
    setModalBusy(true);
    setFeedback({ type: '', text: '' });
    try {
      const res = await sendUnfreezeOtp();
      setUnfreezeModal((prev) => ({ ...prev, otpId: res.otpId, otpMsg: res.message }));
      if (unfreezeModal.inboxOpen) {
        const items = await fetchSandboxInbox();
        setUnfreezeModal((prev) => ({ ...prev, inboxItems: items }));
      }
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    } finally {
      setModalBusy(false);
    }
  };

  // Toggles the sandbox inbox inside the unfreeze modal so testers can read the OTP.
  const handleToggleUnfreezeInbox = async () => {
    if (!unfreezeModal) return;
    const next = !unfreezeModal.inboxOpen;
    if (next) {
      try {
        const items = await fetchSandboxInbox();
        setUnfreezeModal((prev) => ({ ...prev, inboxOpen: true, inboxItems: items }));
      } catch (err) {
        setFeedback({ type: 'error', text: err.message });
      }
    } else {
      setUnfreezeModal((prev) => ({ ...prev, inboxOpen: false }));
    }
  };

  // Verifies the unfreeze OTP and restores the account to ACTIVE status, then reloads accounts.
  const handleSubmitUnfreeze = async (e) => {
    e.preventDefault();
    if (!unfreezeModal) return;
    setModalBusy(true);
    setFeedback({ type: '', text: '' });
    try {
      const updated = await unfreezeBankAccount(unfreezeModal.account.accountId, {
        otpId: unfreezeModal.otpId,
        otpCode: unfreezeModal.otpCode.trim(),
        reason: unfreezeModal.reason.trim(),
      });
      setUnfreezeModal(null);
      setFeedback({
        type: 'success',
        text: `Account ${updated.accountNumber} verified via OTP and is now ACTIVE.`,
      });
      await loadData();
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    } finally {
      setModalBusy(false);
    }
  };

  // Fetches and displays the status/freeze audit timeline modal for a specific account.
  const handleOpenHistory = async (acct) => {
    try {
      const items = await fetchAccountHistory(acct.accountId);
      setHistoryModal({ accountNumber: acct.accountNumber, items });
    } catch (err) {
      setFeedback({ type: 'error', text: err.message });
    }
  };

  const frozenCount = summary?.accounts?.filter((a) => a.status === 'FROZEN').length ?? 0;

  return (
    <AppShell
      title={user ? `Welcome back, ${user.fullName}` : 'Accounts & Overview'}
      subtitle={user ? `${user.email} • FinCore Digital Banking` : 'Loading your banking summary...'}
      onLoggedOut={onLoggedOut}
    >
      <section className="kpi-grid">
        <div className="kpi-card kpi-navy">
          <div className="kpi-label">Total Portfolio Balance</div>
          <div className="kpi-value">{formatInr(summary?.totalBalance)}</div>
          <div className="kpi-foot">Across non-closed accounts</div>
        </div>
        <div className="kpi-card kpi-green">
          <div className="kpi-label">Active Accounts</div>
          <div className="kpi-value">{summary?.activeAccounts ?? 0}</div>
          <div className="kpi-foot">{summary?.totalAccounts ?? 0} total accounts</div>
        </div>
        <div className="kpi-card kpi-purple">
          <div className="kpi-label">Frozen / Holds</div>
          <div className="kpi-value">{frozenCount}</div>
          <div className="kpi-foot">{frozenCount === 0 ? 'All accounts healthy' : 'Action available'}</div>
        </div>
        <div className="kpi-card kpi-teal">
          <div className="kpi-label">Quick Services</div>
          <div className="kpi-quick-links">
            <Link to="/beneficiaries">Payees</Link>
            <Link to="/notifications">Alerts</Link>
            <Link to="/security">Security</Link>
          </div>
          <div className="kpi-foot">Instant portal shortcuts</div>
        </div>
      </section>

      {feedback.text && (
        <div className={`alert ${feedback.type === 'error' ? 'alert-error' : 'alert-success'}`}>
          {feedback.text}
        </div>
      )}

      <section className="dashboard-split">
        <div className="panel-card">
          <div className="panel-header">
            <h2 className="section-title" style={{ marginBottom: 0 }}>
              Your Bank Accounts
            </h2>
            <span className="pill">{summary?.accounts?.length ?? 0} Accounts</span>
          </div>

          {!summary || summary.accounts.length === 0 ? (
            <div className="empty-state">
              <strong>No bank accounts opened yet</strong>
              <p className="muted-text">
                Use the 3-step onboarding wizard on the right to open your first FinCore Savings or Current account.
              </p>
            </div>
          ) : (
            <div className="account-list">
              {summary.accounts.map((acct) => {
                const revealed = !!revealedIds[acct.accountId];
                return (
                  <article key={acct.accountId} className="bank-card">
                    <div className="bank-card-top">
                      <div>
                        <div className="bank-card-type">{acct.typeName}</div>
                        <div className="bank-card-num">
                          <span>{revealed ? acct.accountNumber : maskAcctNo(acct.accountNumber)}</span>
                          <button
                            type="button"
                            className="tiny-action"
                            onClick={() => toggleReveal(acct.accountId)}
                          >
                            {revealed ? 'Hide' : 'Reveal'}
                          </button>
                          <button
                            type="button"
                            className="tiny-action"
                            onClick={() => copyText(acct.ifscCode, 'IFSC')}
                          >
                            Copy IFSC
                          </button>
                        </div>
                      </div>
                      <div className="badge-row">
                        <span className="kyc-badge">KYC {acct.kycStatus}</span>
                        <span className={`status-badge status-${acct.status.toLowerCase()}`}>
                          {acct.status}
                        </span>
                      </div>
                    </div>

                    <div className="bank-card-balance-row">
                      <div>
                        <div className="bank-card-bal-label">Available Balance</div>
                        <div className="bank-card-balance">{formatInr(acct.balance)}</div>
                      </div>
                      <div className="bank-card-branch">
                        <div>{acct.branchName}</div>
                        <div className="muted-text">IFSC: {acct.ifscCode}</div>
                      </div>
                    </div>

                    <div className="bank-card-meta">
                      <span>Daily Limit: <strong>{formatInr(acct.dailyTransferLimit)}</strong></span>
                      <span>Rate: <strong>{acct.interestRate}% p.a.</strong></span>
                      <span>Mode: {acct.modeOfOperation}</span>
                      <span>Nominee: {acct.nomineeName || '—'}</span>
                      <span>PAN: {acct.maskedPan || '—'}</span>
                    </div>

                    {acct.status === 'FROZEN' && (
                      <div className="freeze-banner">
                        <strong>{acct.freezeType || 'FROZEN'}</strong> &bull; Reason:{' '}
                        {acct.freezeReasonCode || 'N/A'} &bull; By: {acct.frozenByType || 'CUSTOMER'}
                        {acct.frozenByType === 'COMPLIANCE' && (
                          <div className="muted-text">
                            Compliance holds can only be lifted by an administrator/branch.
                          </div>
                        )}
                      </div>
                    )}

                    <div className="account-actions">
                      {acct.status === 'ACTIVE' && (
                        <button
                          type="button"
                          className="btn-sm btn-warn"
                          onClick={() =>
                            setFreezeModal({
                              account: acct,
                              freezeType: 'DEBIT_FREEZE',
                              reasonCode: 'LOST_DEVICE',
                              reason: '',
                            })
                          }
                        >
                          Freeze
                        </button>
                      )}
                      {acct.status === 'FROZEN' && acct.frozenByType !== 'COMPLIANCE' && (
                        <button
                          type="button"
                          className="btn-sm btn-ok"
                          onClick={() =>
                            setUnfreezeModal({
                              account: acct,
                              otpId: null,
                              otpCode: '',
                              otpMsg: '',
                              reason: '',
                              inboxOpen: false,
                              inboxItems: [],
                            })
                          }
                        >
                          Unfreeze (OTP)
                        </button>
                      )}
                      <button
                        type="button"
                        className="btn-sm btn-link"
                        onClick={() => handleOpenHistory(acct)}
                      >
                        Timeline
                      </button>
                      {acct.status !== 'CLOSED' && acct.frozenByType !== 'COMPLIANCE' && (
                        <button
                          type="button"
                          className="btn-sm btn-danger"
                          onClick={() => handleClose(acct.accountId)}
                        >
                          Close
                        </button>
                      )}
                    </div>
                  </article>
                );
              })}
            </div>
          )}
        </div>

        <OpenAccountWizard
          accountTypes={accountTypes}
          branches={branches}
          onCreated={async (created) => {
            setFeedback({
              type: 'success',
              text: `Opened ${created.typeName} (${created.accountNumber}) at ${created.branchName} with ${formatInr(created.balance)}.`,
            });
            await loadData();
          }}
          onError={(msg) => setFeedback(msg ? { type: 'error', text: msg } : { type: '', text: '' })}
        />
      </section>

      {freezeModal && (
        <div className="modal-backdrop" onClick={() => setFreezeModal(null)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <h3 className="section-title">Freeze Account {maskAcctNo(freezeModal.account.accountNumber)}</h3>
            <form onSubmit={handleSubmitFreeze}>
              <div className="field">
                <label htmlFor="freezeType">Freeze Type</label>
                <select
                  id="freezeType"
                  className="select-input"
                  value={freezeModal.freezeType}
                  onChange={(e) => setFreezeModal({ ...freezeModal, freezeType: e.target.value })}
                >
                  <option value="DEBIT_FREEZE">Debit Freeze (blocks outgoing transfers; credits allowed)</option>
                  <option value="TOTAL_FREEZE">Total Freeze (blocks both debits and credits)</option>
                </select>
              </div>
              <div className="field">
                <label htmlFor="reasonCode">Reason Code</label>
                <select
                  id="reasonCode"
                  className="select-input"
                  value={freezeModal.reasonCode}
                  onChange={(e) => setFreezeModal({ ...freezeModal, reasonCode: e.target.value })}
                >
                  {FREEZE_REASON_CODES.map((r) => (
                    <option key={r.value} value={r.value}>
                      {r.label}
                    </option>
                  ))}
                </select>
              </div>
              <div className="field">
                <label htmlFor="freezeNote">Additional Note (optional)</label>
                <input
                  id="freezeNote"
                  type="text"
                  maxLength={255}
                  placeholder="e.g. Misplaced phone while travelling"
                  value={freezeModal.reason}
                  onChange={(e) => setFreezeModal({ ...freezeModal, reason: e.target.value })}
                />
              </div>
              <div className="wizard-nav">
                <button type="button" className="btn-secondary" onClick={() => setFreezeModal(null)}>
                  Cancel
                </button>
                <button type="submit" className="btn btn-primary" disabled={modalBusy}>
                  {modalBusy ? 'Freezing...' : 'Confirm Freeze'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {unfreezeModal && (
        <div className="modal-backdrop" onClick={() => setUnfreezeModal(null)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <h3 className="section-title">Unfreeze Account {maskAcctNo(unfreezeModal.account.accountNumber)}</h3>
            <p className="muted-text" style={{ marginBottom: '0.85rem' }}>
              For security, lifting a freeze requires OTP verification sent to your registered Email / SMS.
            </p>
            <div className="otp-actions-row" style={{ marginBottom: '0.75rem' }}>
              <button type="button" className="btn-sm btn-ok" onClick={handleSendUnfreezeOtp} disabled={modalBusy}>
                {unfreezeModal.otpId ? 'Resend OTP' : 'Send Unfreeze OTP'}
              </button>
              <button type="button" className="btn-sm btn-link" onClick={handleToggleUnfreezeInbox}>
                {unfreezeModal.inboxOpen ? 'Hide Sandbox Inbox' : 'View Sandbox Inbox'}
              </button>
            </div>
            {unfreezeModal.otpMsg && <div className="field-hint" style={{ marginBottom: '0.6rem' }}>{unfreezeModal.otpMsg}</div>}
            {unfreezeModal.inboxOpen && (
              <div className="sandbox-inbox" style={{ marginBottom: '0.75rem' }}>
                {unfreezeModal.inboxItems.slice(0, 3).map((item) => (
                  <div key={item.notificationId} className="sandbox-msg">
                    <div className="sandbox-msg-title">[{item.channel}] {item.subject}</div>
                    <div>{item.body}</div>
                  </div>
                ))}
              </div>
            )}
            <form onSubmit={handleSubmitUnfreeze}>
              <div className="field">
                <label htmlFor="unfreezeOtp">6-Digit OTP</label>
                <input
                  id="unfreezeOtp"
                  type="text"
                  maxLength={6}
                  value={unfreezeModal.otpCode}
                  onChange={(e) => setUnfreezeModal({ ...unfreezeModal, otpCode: e.target.value })}
                  placeholder="Enter 6-digit OTP"
                  required
                />
              </div>
              <div className="field">
                <label htmlFor="unfreezeReason">Reason (optional)</label>
                <input
                  id="unfreezeReason"
                  type="text"
                  maxLength={255}
                  placeholder="e.g. Found phone, secured account"
                  value={unfreezeModal.reason}
                  onChange={(e) => setUnfreezeModal({ ...unfreezeModal, reason: e.target.value })}
                />
              </div>
              <div className="wizard-nav">
                <button type="button" className="btn-secondary" onClick={() => setUnfreezeModal(null)}>
                  Cancel
                </button>
                <button
                  type="submit"
                  className="btn btn-primary"
                  disabled={modalBusy || !unfreezeModal.otpId || unfreezeModal.otpCode.trim().length !== 6}
                >
                  {modalBusy ? 'Verifying...' : 'Verify & Unfreeze'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {historyModal && (
        <div className="modal-backdrop" onClick={() => setHistoryModal(null)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <h3 className="section-title">Account Timeline — {historyModal.accountNumber}</h3>
            <div className="timeline-list">
              {historyModal.items.map((h) => (
                <div key={h.historyId} className="timeline-item">
                  <strong>{h.oldStatus || 'NEW'} &rarr; {h.newStatus}</strong>{' '}
                  {h.freezeType && <span className="tag-soon">{h.freezeType}</span>}
                  {h.reasonCode && <div className="field-hint">Code: {h.reasonCode}</div>}
                  <div className="muted-text">{h.reason}</div>
                  <div className="field-hint">{new Date(h.changedAt).toLocaleString()}</div>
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
