/**
 * Real-Time Password Strength Meter (PasswordStrength.jsx)
 *
 * 1. Previous Flow:
 *    Rendered beneath new-password fields in `RegisterPage`, `ForgotPasswordPage`, and `SecurityPage`,
 *    receiving the current `password` string prop as the user types.
 *
 * 2. Current Responsibility:
 *    Evaluates the password against the backend policy rules (12–72 chars, uppercase, lowercase,
 *    number, special character) using `checkPasswordRules()`, then renders a color-coded progress
 *    bar (`weak` / `medium` / `strong`) and checklist. Provides instant client-side feedback only;
 *    the Spring Boot backend still enforces the policy on submit.
 *
 * 3. Next Flow:
 *    Pure UI component — no API calls or navigation. Parent form submits the password when ready.
 */
// Evaluates each password-policy rule and returns `{ label, ok }` items for the checklist and meter.
export function checkPasswordRules(password) {
  return [
    { label: '12–72 characters', ok: password.length >= 12 && password.length <= 72 },
    { label: 'Uppercase letter', ok: /[A-Z]/.test(password) },
    { label: 'Lowercase letter', ok: /[a-z]/.test(password) },
    { label: 'Number', ok: /\d/.test(password) },
    { label: 'Special character', ok: /[^A-Za-z0-9]/.test(password) },
  ];
}

// Computes a Weak / Medium / Strong score from the passed rules; renders nothing when input is empty.
export default function PasswordStrength({ password }) {
  if (!password) return null;
  const rules = checkPasswordRules(password);
  const passed = rules.filter((r) => r.ok).length;
  const label = passed <= 2 ? 'Weak' : passed <= 4 ? 'Medium' : 'Strong';
  const cls = passed <= 2 ? 'weak' : passed <= 4 ? 'medium' : 'strong';

  return (
    <div className="pw-strength">
      <div className="pw-bar-track">
        <div
          className={`pw-bar-fill pw-${cls}`}
          style={{ width: `${(passed / rules.length) * 100}%` }}
        />
      </div>
      <div className={`pw-strength-label pw-text-${cls}`}>Strength: {label}</div>
      <ul className="pw-rules">
        {rules.map((r) => (
          <li key={r.label} className={r.ok ? 'ok' : ''}>
            {r.ok ? '✓' : '•'} {r.label}
          </li>
        ))}
      </ul>
    </div>
  );
}
