package com.fincore.account;

import jakarta.validation.constraints.Size;

/**
 * Optional request body DTO carrying a human-readable reason for account closure or admin unfreeze.
 *
 * <p><strong>Previous Flow:</strong> Sent by `DashboardPage.jsx` via `accountApi.closeBankAccount(...)`
 * (`POST /api/accounts/{accountId}/close`) or by an admin client calling
 * `PATCH /api/accounts/admin/{accountId}/unfreeze`.
 *
 * <p><strong>Current Responsibility:</strong> Caps `reason` at 255 characters via `@Size` to match
 * the Oracle `ACCOUNT_STATUS_HISTORY.REASON` column (`VARCHAR2(255)`).
 *
 * <p><strong>Next Flow:</strong> Passed as a validated argument to `AccountController` →
 * `AccountServiceImpl.closeAccount(...)` or `adminUnfreezeAccount(...)`. Violations trigger HTTP
 * `400 Bad Request` via `GlobalExceptionHandler.handleValidation(...)`.
 */
public record AccountStatusRequest(
        @Size(max = 255, message = "Reason cannot exceed 255 characters")
        String reason
) {}
