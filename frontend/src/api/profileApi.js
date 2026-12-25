/**
 * Customer Profile & Contact Verification API Helper (profileApi.js)
 *
 * 1. Previous Flow:
 *    Called by `ProfilePage.jsx` when loading/saving personal & KYC details or completing
 *    OTP-verified email and mobile number changes.
 *
 * 2. Current Responsibility:
 *    Wraps protected profile endpoints using `authorizedFetch` from `authApi.js` (in-memory JWT,
 *    HttpOnly refresh cookie `credentials: 'include'`, and 401 auto-refresh retry).
 *    Email and mobile updates are split into send-OTP + verify steps so unverified contact info
 *    cannot replace a customer's recovery/security channel.
 *
 * 3. Next Flow:
 *    Calls Vite `/api` proxy -> Spring Boot `CustomerController` under `/api/customers/profile`:
 *    `GET /`, `PUT /`, `POST /email/send-otp`, `POST /email/verify`,
 *    `POST /mobile/send-otp`, and `POST /mobile/verify`.
 */
import { authorizedFetch } from './authApi';

// Fetches the customer's profile and masked KYC indicators (GET /api/customers/profile).
export function fetchProfile() {
  return authorizedFetch('/api/customers/profile');
}

// Updates personal name and optional PAN/Aadhaar KYC values (PUT /api/customers/profile).
export function updateProfile(payload) {
  return authorizedFetch('/api/customers/profile', {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

// Requests a verification OTP to confirm ownership of a new email (POST /api/customers/profile/email/send-otp).
export function requestEmailChangeOtp(newEmail) {
  return authorizedFetch('/api/customers/profile/email/send-otp', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ newEmail }),
  });
}

// Verifies the email-change OTP and commits the new email address (POST /api/customers/profile/email/verify).
export function confirmEmailChange(payload) {
  return authorizedFetch('/api/customers/profile/email/verify', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

// Requests a verification OTP for a new mobile number (POST /api/customers/profile/mobile/send-otp).
export function requestMobileChangeOtp(newMobileNumber) {
  return authorizedFetch('/api/customers/profile/mobile/send-otp', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ newMobileNumber }),
  });
}

// Verifies the mobile-change OTP and commits the new number (POST /api/customers/profile/mobile/verify).
export function confirmMobileChange(payload) {
  return authorizedFetch('/api/customers/profile/mobile/verify', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}
