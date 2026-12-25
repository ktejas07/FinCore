/**
 * Beneficiary (Payee) API Helper (beneficiaryApi.js)
 *
 * 1. Previous Flow:
 *    Called by `BeneficiariesPage.jsx` when loading, adding, OTP-confirming, toggling,
 *    deleting, or viewing audit history for saved payees.
 *
 * 2. Current Responsibility:
 *    Wraps all beneficiary endpoints using `authorizedFetch` so requests carry the
 *    in-memory Bearer JWT, HttpOnly refresh cookie (`credentials: 'include'`), and
 *    automatic 401 token-refresh retry.
 *    Note: `updateBeneficiary` is exported here for PUT edits even though the current UI
 *    exposes add, confirm, activate, deactivate, delete, and history actions.
 *
 * 3. Next Flow:
 *    Calls Vite `/api` proxy -> Spring Boot `BeneficiaryController` under `/api/beneficiaries`:
 *    `GET /`, `POST /`, `POST /{id}/confirm`, `PUT /{id}`, `PATCH /{id}/activate`,
 *    `PATCH /{id}/deactivate`, `DELETE /{id}`, and `GET /{id}/history`.
 */
import { authorizedFetch } from './authApi';

// Fetches all saved beneficiaries for the authenticated customer (GET /api/beneficiaries).
export function fetchBeneficiaries() {
  return authorizedFetch('/api/beneficiaries');
}

// Registers a new internal/external payee in PENDING_OTP status (POST /api/beneficiaries).
export function addBeneficiary(payload) {
  return authorizedFetch('/api/beneficiaries', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

// Confirms a pending payee with an OTP to activate it and start cooling-off (POST /api/beneficiaries/{id}/confirm).
export function confirmBeneficiary(beneficiaryId, payload) {
  return authorizedFetch(`/api/beneficiaries/${beneficiaryId}/confirm`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

// Updates an existing beneficiary's mutable details (PUT /api/beneficiaries/{id}).
export function updateBeneficiary(beneficiaryId, payload) {
  return authorizedFetch(`/api/beneficiaries/${beneficiaryId}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

// Re-activates an INACTIVE beneficiary (PATCH /api/beneficiaries/{id}/activate).
export function activateBeneficiary(beneficiaryId) {
  return authorizedFetch(`/api/beneficiaries/${beneficiaryId}/activate`, {
    method: 'PATCH',
  });
}

// Temporarily deactivates an ACTIVE beneficiary (PATCH /api/beneficiaries/{id}/deactivate).
export function deactivateBeneficiary(beneficiaryId) {
  return authorizedFetch(`/api/beneficiaries/${beneficiaryId}/deactivate`, {
    method: 'PATCH',
  });
}

// Removes a saved beneficiary (DELETE /api/beneficiaries/{id}).
export function deleteBeneficiary(beneficiaryId) {
  return authorizedFetch(`/api/beneficiaries/${beneficiaryId}`, {
    method: 'DELETE',
  });
}

// Loads the status/action audit log for a beneficiary (GET /api/beneficiaries/{id}/history).
export function fetchBeneficiaryHistory(beneficiaryId) {
  return authorizedFetch(`/api/beneficiaries/${beneficiaryId}/history`);
}
