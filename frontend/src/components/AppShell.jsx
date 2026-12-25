/**
 * Authenticated Portal Layout Shell (AppShell.jsx)
 *
 * 1. Previous Flow:
 *    Rendered as the outer layout wrapper by all protected pages: `DashboardPage`,
 *    `BeneficiariesPage`, `NotificationsPage`, `ProfilePage`, and `SecurityPage`.
 *
 * 2. Current Responsibility:
 *    Provides the persistent left sidebar (`NavLink` active-route styling + upcoming feature
 *    placeholders), top header bar, unread notification badge, user initials avatar (read from
 *    the in-memory cache via `getCachedUser()`), and Sign Out button (`useNavigate`).
 *    Fetches the unread badge count in a `useEffect` whenever the page `title` changes.
 *
 * 3. Next Flow:
 *    - Calls `GET /api/notifications/unread-count` (`notificationApi.fetchUnreadCount()` -> Vite `/api`
 *      proxy -> Spring Boot `NotificationController`).
 *    - Clicking a `NavLink` or the Alerts `Link` navigates to `/dashboard`, `/beneficiaries`,
 *      `/notifications`, `/profile`, or `/security`.
 *    - Clicking Sign Out calls `POST /api/auth/logout`, clears the in-memory JWT + cookie, runs
 *      `onLoggedOut()` to update `App.jsx`, and redirects to `/login`.
 */
import { useEffect, useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { getCachedUser, logoutCustomer } from '../api/authApi';
import { fetchUnreadCount } from '../api/notificationApi';

const NAV_ITEMS = [
  { to: '/dashboard', label: 'Accounts & Overview', short: 'AC' },
  { to: '/beneficiaries', label: 'Beneficiaries', short: 'BF' },
  { to: '/notifications', label: 'Notifications', short: 'NT', badgeKey: 'unread' },
  { to: '/profile', label: 'Profile & KYC', short: 'PR' },
  { to: '/security', label: 'Security & Sessions', short: 'SC' },
];

const UPCOMING_NAV = [
  { label: 'Fund Transfer', tag: 'M5' },
  { label: 'Ledger & Statements', tag: 'M6' },
  { label: 'Cards & Limits', tag: 'M8' },
  { label: 'Deposits & Loans', tag: 'M9' },
];

export default function AppShell({ title, subtitle, onLoggedOut, children }) {
  const navigate = useNavigate();
  const user = getCachedUser();
  const [unread, setUnread] = useState(0);

  // Refresh the unread notification badge whenever the user switches to a different page title.
  useEffect(() => {
    let active = true;
    fetchUnreadCount()
      .then((res) => {
        if (active) setUnread(res?.unreadCount ?? 0);
      })
      .catch(() => {});
    return () => {
      active = false;
    };
  }, [title]);

  // Revoke the backend session cookie, clear in-memory auth state, and redirect to /login.
  const handleLogout = async () => {
    await logoutCustomer();
    onLoggedOut?.();
    navigate('/login', { replace: true });
  };

  const initials = (user?.fullName || 'FC')
    .split(' ')
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0].toUpperCase())
    .join('');

  return (
    <div className="app-layout">
      <aside className="sidebar">
        <div className="sidebar-brand">
          <div className="brand-mark">F</div>
          <div>
            <div className="brand-name">FINCORE</div>
            <div className="brand-sub">Digital Banking</div>
          </div>
        </div>

        <nav className="sidebar-nav">
          <div className="nav-section-label">Banking</div>
          {NAV_ITEMS.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              className={({ isActive }) => `sidebar-link ${isActive ? 'active' : ''}`}
            >
              <span className="nav-icon">{item.short}</span>
              <span className="nav-text">{item.label}</span>
              {item.badgeKey === 'unread' && unread > 0 && (
                <span className="nav-badge">{unread > 99 ? '99+' : unread}</span>
              )}
            </NavLink>
          ))}

          <div className="nav-section-label" style={{ marginTop: '1.25rem' }}>
            Upcoming
          </div>
          {UPCOMING_NAV.map((item) => (
            <div key={item.label} className="sidebar-link disabled">
              <span className="nav-icon dim">{item.tag}</span>
              <span className="nav-text">{item.label}</span>
              <span className="nav-soon">Soon</span>
            </div>
          ))}
        </nav>

        <div className="sidebar-footer">
          <div className="sidebar-user">
            <div className="avatar">{initials}</div>
            <div className="sidebar-user-meta">
              <div className="sidebar-user-name">{user?.fullName || 'Customer'}</div>
              <div className="sidebar-user-id">ID #{user?.customerId ?? '—'}</div>
            </div>
          </div>
          <button type="button" className="sidebar-logout" onClick={handleLogout}>
            Sign Out
          </button>
        </div>
      </aside>

      <div className="app-main">
        <header className="app-topbar">
          <div>
            <h1 className="page-title">{title}</h1>
            {subtitle && <p className="page-subtitle">{subtitle}</p>}
          </div>
          <div className="topbar-actions">
            <Link to="/notifications" className="bell-btn" title="Notifications">
              <span>Alerts</span>
              {unread > 0 && <span className="bell-count">{unread}</span>}
            </Link>
            <div className="topbar-avatar" title={user?.email || ''}>
              {initials}
            </div>
          </div>
        </header>

        <main className="app-content">{children}</main>
      </div>
    </div>
  );
}
