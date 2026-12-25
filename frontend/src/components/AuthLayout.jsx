/**
 * Split-Screen Public Auth Layout (AuthLayout.jsx)
 *
 * 1. Previous Flow:
 *    Rendered as the wrapper component by `LoginPage`, `RegisterPage`, and `ForgotPasswordPage`
 *    when the user is unauthenticated.
 *
 * 2. Current Responsibility:
 *    Pure presentational layout that pairs a left FinCore branding/feature panel (`title`,
 *    `subtitle`, `features`, `footerText`) with a right form card (`children`).
 *    No hooks, state, or API calls live here so all public auth pages share one consistent look.
 *
 * 3. Next Flow:
 *    Renders whatever form JSX the parent auth page passes as `children` (forms handle navigation
 *    and backend API calls themselves).
 */
export default function AuthLayout({ title, subtitle, features, footerText, children }) {
  return (
    <div className="auth-shell">
      <section className="brand-panel">
        <div className="brand-badge">
          <span className="brand-dot" />
          <span>FINCORE</span>
        </div>

        <div className="brand-hero">
          <h1>{title}</h1>
          <p>{subtitle}</p>
          <div className="brand-features">
            {features.map((item) => (
              <div key={item} className="brand-feature">
                {item}
              </div>
            ))}
          </div>
        </div>

        <div className="brand-footer">{footerText}</div>
      </section>

      <section className="form-panel">
        <div className="auth-card">{children}</div>
      </section>
    </div>
  );
}
