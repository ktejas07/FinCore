/**
 * Reusable Password Field with Show/Hide Toggle (PasswordInput.jsx)
 *
 * 1. Previous Flow:
 *    Used inside forms on `LoginPage`, `RegisterPage`, `ForgotPasswordPage`, and `SecurityPage`.
 *
 * 2. Current Responsibility:
 *    Wraps a controlled `<input>` with a local `useState(false)` `visible` flag to switch between
 *    `type="password"` and `type="text"`. Forwards `id`, `name`, `value`, `onChange`, validation,
 *    and `autoComplete` props, and sets `aria-label` on the toggle button for accessibility.
 *
 * 3. Next Flow:
 *    No backend call; passes input changes straight up to the parent page via `onChange`.
 */
import { useState } from 'react';

export default function PasswordInput({
  id,
  name,
  value,
  onChange,
  placeholder,
  autoComplete,
  minLength,
  maxLength = 72,
  required = false,
}) {
  const [visible, setVisible] = useState(false);

  return (
    <div className="password-wrap">
      <input
        id={id}
        name={name}
        type={visible ? 'text' : 'password'}
        value={value}
        onChange={onChange}
        placeholder={placeholder}
        autoComplete={autoComplete}
        minLength={minLength}
        maxLength={maxLength}
        required={required}
      />
      <button
        type="button"
        className="pw-toggle"
        onClick={() => setVisible((v) => !v)}
        aria-label={visible ? 'Hide password' : 'Show password'}
      >
        {visible ? 'Hide' : 'Show'}
      </button>
    </div>
  );
}
