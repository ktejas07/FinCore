/**
 * Bank Account API Helper (accountApi.js)
 *
 * 1. Previous Flow:
 *    Called by `DashboardPage.jsx` (loading summary/catalogs, freeze/unfreeze/close/history)
 *    and `OpenAccountWizard.jsx` (opening a new bank account).
 *
 * 2. Current Responsibility:
 *    Provides typed-by-convention wrapper functions around `authorizedFetch` from `authApi.js`
 *    so every account request automatically includes the in-memory JWT, HttpOnly refresh cookie
 *    (`credentials: 'include'`), and 401 auto-refresh retry logic.
 *
 * 3. Next Flow:
 *    Calls Vite `/api` proxy -> Spring Boot `AccountController` endpoints under `/api/accounts`:
 *    `GET /types`, `GET /branches`, `GET /`, `POST /`, `PATCH /{id}/freeze`, `PATCH /{id}/unfreeze`,
 *    `POST /{id}/close`, and `GET /{id}/history`.
 */
import { authorizedFetch } from './authApi';

// Fetches available account types (e.g., Savings, Current) and their rates/minimums (GET /api/accounts/types).
export function fetchAccountTypes() {
  return authorizedFetch('/api/accounts/types');
}

// Fetches selectable bank branches with IFSC codes (GET /api/accounts/branches).
export function fetchBranches() {
  return authorizedFetch('/api/accounts/branches');
}

// Fetches the logged-in customer's accounts and portfolio totals (GET /api/accounts).
export function fetchMyAccounts() {
  return authorizedFetch('/api/accounts');
}

// Opens a new bank account using KYC + OTP verification details (POST /api/accounts).
export function openBankAccount(payload) {
  return authorizedFetch('/api/accounts', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

// Places a DEBIT_FREEZE or TOTAL_FREEZE on an account (PATCH /api/accounts/{accountId}/freeze).
export function freezeBankAccount(accountId, payload) {
  return authorizedFetch(`/api/accounts/${accountId}/freeze`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

// Lifts a customer freeze after OTP verification (PATCH /api/accounts/{accountId}/unfreeze).
export function unfreezeBankAccount(accountId, payload) {
  return authorizedFetch(`/api/accounts/${accountId}/unfreeze`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

// Permanently closes an eligible account with a reason (POST /api/accounts/{accountId}/close).
export function closeBankAccount(accountId, reason) {
  return authorizedFetch(`/api/accounts/${accountId}/close`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ reason }),
  });
}

// Loads the status/freeze audit timeline for an account (GET /api/accounts/{accountId}/history).
export function fetchAccountHistory(accountId) {
  return authorizedFetch(`/api/accounts/${accountId}/history`);
}
