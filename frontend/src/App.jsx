/**
 * Root Router & Session Gate (App.jsx)
 *
 * 1. Previous Flow:
 *    Mounted directly by `main.jsx` when the page loads or refreshes.
 *
 * 2. Current Responsibility:
 *    Acts as the central router and authentication guard. Uses `useState` (`checking`,
 *    `authenticated`) and a startup `useEffect` to perform a silent session bootstrap via
 *    `restoreSession()`. WHY: Because the JWT access token lives only in memory (not localStorage)
 *    to reduce XSS exposure, a full page reload clears it; checking the HttpOnly refresh cookie
 *    once on boot silently restores valid sessions without flashing the login screen.
 *
 * 3. Next Flow:
 *    Calls `POST /api/auth/refresh` (via `authApi.restoreSession()` -> Vite `/api` proxy -> Spring Boot
 *    `AuthController`), then renders:
 *    - Public routes (when logged out): `/login` -> `LoginPage`, `/register` -> `RegisterPage`,
 *      `/forgot-password` -> `ForgotPasswordPage`.
 *    - Protected routes (when logged in): `/dashboard` -> `DashboardPage`,
 *      `/beneficiaries` -> `BeneficiariesPage`, `/notifications` -> `NotificationsPage`,
 *      `/profile` -> `ProfilePage`, `/security` -> `SecurityPage`.
 */
import { useEffect, useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { restoreSession } from './api/authApi';
import LoginPage from './pages/LoginPage';
import RegisterPage from './pages/RegisterPage';
import ForgotPasswordPage from './pages/ForgotPasswordPage';
import DashboardPage from './pages/DashboardPage';
import SecurityPage from './pages/SecurityPage';
import BeneficiariesPage from './pages/BeneficiariesPage';
import NotificationsPage from './pages/NotificationsPage';
import ProfilePage from './pages/ProfilePage';

export default function App() {
  const [checking, setChecking] = useState(true);
  const [authenticated, setAuthenticated] = useState(false);

  // Silent session bootstrap: try rotating the HttpOnly refresh cookie into a fresh in-memory JWT.
  // The `active` flag prevents setting state if React unmounts the component before the request finishes.
  useEffect(() => {
    let active = true;
    restoreSession().then((ok) => {
      if (active) {
        setAuthenticated(ok);
        setChecking(false);
      }
    });
    return () => {
      active = false;
    };
  }, []);

  // Wait for the startup refresh check before rendering routes so users don't see a brief login redirect.
  if (checking) {
    return (
      <div className="boot-screen">
        <div className="brand-mark">F</div>
        <div>Verifying secure FinCore session...</div>
      </div>
    );
  }

  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<Navigate to={authenticated ? '/dashboard' : '/login'} replace />} />
        <Route
          path="/login"
          element={
            authenticated ? (
              <Navigate to="/dashboard" replace />
            ) : (
              <LoginPage onAuthenticated={() => setAuthenticated(true)} />
            )
          }
        />
        <Route
          path="/register"
          element={authenticated ? <Navigate to="/dashboard" replace /> : <RegisterPage />}
        />
        <Route
          path="/forgot-password"
          element={authenticated ? <Navigate to="/dashboard" replace /> : <ForgotPasswordPage />}
        />
        <Route
          path="/dashboard"
          element={
            authenticated ? (
              <DashboardPage onLoggedOut={() => setAuthenticated(false)} />
            ) : (
              <Navigate to="/login" replace />
            )
          }
        />
        <Route
          path="/beneficiaries"
          element={
            authenticated ? (
              <BeneficiariesPage onLoggedOut={() => setAuthenticated(false)} />
            ) : (
              <Navigate to="/login" replace />
            )
          }
        />
        <Route
          path="/notifications"
          element={
            authenticated ? (
              <NotificationsPage onLoggedOut={() => setAuthenticated(false)} />
            ) : (
              <Navigate to="/login" replace />
            )
          }
        />
        <Route
          path="/profile"
          element={
            authenticated ? (
              <ProfilePage onLoggedOut={() => setAuthenticated(false)} />
            ) : (
              <Navigate to="/login" replace />
            )
          }
        />
        <Route
          path="/security"
          element={
            authenticated ? (
              <SecurityPage onLoggedOut={() => setAuthenticated(false)} />
            ) : (
              <Navigate to="/login" replace />
            )
          }
        />
        <Route path="*" element={<Navigate to={authenticated ? '/dashboard' : '/login'} replace />} />
      </Routes>
    </BrowserRouter>
  );
}
