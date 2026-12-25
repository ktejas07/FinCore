/**
 * Authenticated OTP & Sandbox Inbox API Helper (otpApi.js)
 *
 * 1. Previous Flow:
 *    Called by `OpenAccountWizard.jsx` (KYC OTP), `DashboardPage.jsx` (unfreeze OTP),
 *    `BeneficiariesPage.jsx` (payee OTP resend), and `ProfilePage.jsx` (sandbox inbox).
 *
 * 2. Current Responsibility:
 *    Wraps authenticated OTP endpoints via `authorizedFetch` (in-memory JWT, HttpOnly refresh
 *    cookie `credentials: 'include'`, and single 401 refresh retry). Pre-login OTPs (login,
 *    registration, forgot-password) live in `authApi.js` instead because no JWT exists yet.
 *
 * 3. Next Flow:
 *    Calls Vite `/api` proxy -> Spring Boot `OtpController` under `/api/otp`:
 *    `POST /kyc/send`, `POST /kyc/verify`, `POST /beneficiary/send`, `POST /unfreeze/send`,
 *    and `GET /sandbox-inbox`.
 */
import { authorizedFetch } from './authApi';

// Sends a KYC verification OTP for opening a new bank account (POST /api/otp/kyc/send).
export function sendKycOtp() {
  return authorizedFetch('/api/otp/kyc/send', { method: 'POST' });
}

// Verifies the 6-digit KYC OTP against its otpId (POST /api/otp/kyc/verify).
export function verifyKycOtp(otpId, otpCode) {
  return authorizedFetch('/api/otp/kyc/verify', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ otpId, otpCode }),
  });
}

// Resends an OTP for confirming a pending beneficiary (POST /api/otp/beneficiary/send).
export function sendBeneficiaryOtp() {
  return authorizedFetch('/api/otp/beneficiary/send', { method: 'POST' });
}

// Sends an OTP required before lifting a customer account freeze (POST /api/otp/unfreeze/send).
export function sendUnfreezeOtp() {
  return authorizedFetch('/api/otp/unfreeze/send', { method: 'POST' });
}

// Reads simulated Email/SMS OTP messages for the signed-in user (GET /api/otp/sandbox-inbox).
export function fetchSandboxInbox() {
  return authorizedFetch('/api/otp/sandbox-inbox');
}
