/**
 * Authentication & Authorized HTTP Client (authApi.js)
 *
 * 1. Previous Flow:
 *    Called on startup by `App.jsx`, on auth actions by `LoginPage`, `RegisterPage`,
 *    `ForgotPasswordPage`, `SecurityPage`, `AppShell`, `DashboardPage`, and as the shared
 *    `authorizedFetch` transport by every other file in `src/api/`.
 *
 * 2. Current Responsibility:
 *    Centralizes session state and HTTP requests through the Vite `/api` proxy (configured in
 *    `vite.config.js` to forward to Spring Boot on `http://localhost:8080`).
 *    Key security patterns:
 *    - In-memory JWT (`accessToken`) instead of `localStorage` so injected scripts cannot easily
 *      exfiltrate a persisted token.
 *    - `credentials: 'include'` on every `fetch` so the browser automatically sends/receives the
 *      HttpOnly rotating refresh-token cookie managed by the backend.
 *    - Request deduplication (`refreshInFlight`) in `restoreSession()` so parallel startup/401 calls
 *      share one refresh request instead of racing and triggering refresh-token reuse detection.
 *    - Single automatic 401 retry in `authorizedFetch()` to silently refresh expired access tokens.
 *    - Consistent error parsing (including HTTP 429 rate-limit messages and `validationErrors`).
 *
 * 3. Next Flow:
 *    Sends requests via Vite `/api` proxy to Spring Boot:
 *    - `AuthController`: `POST /api/auth/login`, `/api/auth/login/otp/send`, `/api/auth/login/otp/verify`,
 *      `/api/auth/refresh`, `/api/auth/logout`, `/api/auth/logout-all`, `/api/auth/verify-registration`,
 *      `/api/auth/resend-verification`, `/api/auth/forgot-password`, `/api/auth/reset-password`,
 *      `/api/auth/change-password`, and `GET /api/auth/sandbox-inbox`.
 *    - `CurrentUserController`: `GET /api/auth/me`.
 *    - `CustomerController`: `POST /api/customers/register`.
 */
// Module-scoped memory cache: cleared automatically on tab refresh or logout (never stored in localStorage).
let accessToken = null;
let currentUserCache = null;
// Tracks an active /api/auth/refresh promise so concurrent callers share one cookie rotation.
let refreshInFlight = null;

// Returns the current in-memory JWT access token (or null if unauthenticated).
export function getToken() {
  return accessToken;
}

// Returns the basic logged-in user summary cached from the latest login/refresh response.
export function getCachedUser() {
  return currentUserCache;
}

// Stores the fresh access token and basic customer info in memory after login, OTP verify, or refresh.
export function saveSession(loginData) {
  accessToken = loginData.accessToken;
  currentUserCache = {
    customerId: loginData.customerId,
    fullName: loginData.fullName,
    email: loginData.email,
  };
}

// Wipes the in-memory JWT and user cache on logout, password change, or failed session restore.
export function clearSession() {
  accessToken = null;
  currentUserCache = null;
}

// Parses JSON safely without throwing on empty bodies or non-JSON error responses (e.g., 502 HTML).
async function parseJsonSafe(res) {
  try {
    return await res.json();
  } catch {
    return null;
  }
}

// Shared fetch helper for public/unauthenticated endpoints; includes cookies and normalizes API errors.
async function request(url, options = {}) {
  const res = await fetch(url, {
    credentials: 'include',
    ...options,
  });
  const data = await parseJsonSafe(res);

  if (!res.ok) {
    const err = new Error(
      data?.message ||
        (res.status === 429
          ? 'Too many requests. Please wait a moment and try again.'
          : 'Request failed')
    );
    err.status = res.status;
    err.validationErrors = data?.validationErrors || {};
    throw err;
  }

  return data;
}

// Exchanges the HttpOnly refresh cookie for a new in-memory access token via POST /api/auth/refresh.
// Deduplicates concurrent calls with `refreshInFlight` to prevent rotating the same cookie twice.
export async function restoreSession() {
  if (!refreshInFlight) {
    refreshInFlight = fetch('/api/auth/refresh', {
      method: 'POST',
      credentials: 'include',
    })
      .then(async (res) => {
        if (!res.ok) {
          clearSession();
          return false;
        }
        const data = await parseJsonSafe(res);
        if (data?.accessToken) {
          saveSession(data);
          return true;
        }
        clearSession();
        return false;
      })
      .catch(() => {
        clearSession();
        return false;
      })
      .finally(() => {
        refreshInFlight = null;
      });
  }
  return refreshInFlight;
}

// Fetch wrapper for protected APIs: attaches `Authorization: Bearer <token>` and HttpOnly cookies.
// On a 401 response, retries once after calling restoreSession() to handle expired access tokens seamlessly.
export async function authorizedFetch(url, options = {}, retried = false) {
  const headers = {
    ...(options.headers || {}),
    ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
  };

  const res = await fetch(url, {
    credentials: 'include',
    ...options,
    headers,
  });

  if (res.status === 401 && !retried) {
    const restored = await restoreSession();
    if (restored) {
      return authorizedFetch(url, options, true);
    }
  }

  const data = await parseJsonSafe(res);
  if (!res.ok) {
    const err = new Error(data?.message || 'Request failed');
    err.status = res.status;
    err.validationErrors = data?.validationErrors || {};
    throw err;
  }
  return data;
}

// Authenticates with email + password (POST /api/auth/login) and caches the returned session in memory.
export async function loginCustomer(payload) {
  const data = await request('/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  saveSession(data);
  return data;
}

// Requests a rate-limited sign-in OTP for an email or mobile number (POST /api/auth/login/otp/send).
export function sendLoginOtp(identifier) {
  return request('/api/auth/login/otp/send', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ identifier }),
  });
}

// Verifies the sign-in OTP (POST /api/auth/login/otp/verify) and stores the returned session in memory.
export async function verifyLoginOtp(payload) {
  const data = await request('/api/auth/login/otp/verify', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  saveSession(data);
  return data;
}

// Revokes the current session on the server (POST /api/auth/logout) and always clears local memory.
export async function logoutCustomer() {
  try {
    await request('/api/auth/logout', { method: 'POST' });
  } finally {
    clearSession();
  }
}

// Revokes every active refresh-token session across all devices (POST /api/auth/logout-all) and clears memory.
export async function logoutAllDevices() {
  try {
    return await authorizedFetch('/api/auth/logout-all', { method: 'POST' });
  } finally {
    clearSession();
  }
}

// Creates a new customer profile with KYC fields (POST /api/customers/register) and triggers email OTP.
export function registerCustomer(payload) {
  return request('/api/customers/register', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

// Verifies the registration email OTP to activate the account (POST /api/auth/verify-registration).
export function verifyRegistration(payload) {
  return request('/api/auth/verify-registration', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

// Sends a fresh registration verification OTP (POST /api/auth/resend-verification).
export function resendVerification(email) {
  return request('/api/auth/resend-verification', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email }),
  });
}

// Starts password recovery by requesting a reset OTP (POST /api/auth/forgot-password).
export function forgotPassword(email) {
  return request('/api/auth/forgot-password', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email }),
  });
}

// Completes password recovery with email, otpId, otpCode, and newPassword (POST /api/auth/reset-password).
export function resetPassword(payload) {
  return request('/api/auth/reset-password', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}

// Changes the signed-in user's password (POST /api/auth/change-password) and clears the local session
// because the backend invalidates existing tokens after a password change.
export async function changePassword(payload) {
  const res = await authorizedFetch('/api/auth/change-password', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  clearSession();
  return res;
}

// Loads the authenticated customer's basic details (GET /api/auth/me) using the in-memory JWT.
export function fetchCurrentUser() {
  return authorizedFetch('/api/auth/me');
}

// Fetches simulated pre-login OTP messages for an email address (GET /api/auth/sandbox-inbox?email=...).
export function fetchAuthSandboxInbox(email) {
  return request(`/api/auth/sandbox-inbox?email=${encodeURIComponent(email)}`);
}
