/**
 * Frontend Entry Point (main.jsx)
 *
 * 1. Previous Flow:
 *    Browser loads `frontend/index.html`, which includes `<script type="module" src="/src/main.jsx">`
 *    and provides the empty `<div id="root"></div>` mount point.
 *
 * 2. Current Responsibility:
 *    Loads global styles (`./index.css`), finds `#root`, and mounts the root `<App />` component
 *    inside React `<StrictMode>` (which runs extra dev-only checks, such as double-invoking effects,
 *    to help catch side-effect bugs early).
 *
 * 3. Next Flow:
 *    Renders `App.jsx`, which bootstraps the session via `POST /api/auth/refresh` and sets up routes.
 */
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import './index.css';
import App from './App.jsx';

// Attach the React component tree to the #root DOM node from index.html.
createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
  </StrictMode>
);
