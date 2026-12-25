package com.fincore.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Validated request DTO for placing a freeze on a bank account.
 *
 * <p><strong>Previous Flow:</strong> Sent by the freeze modal in `DashboardPage.jsx` via
 * `accountApi.freezeBankAccount(...)` (`PATCH /api/accounts/{accountId}/freeze`), or by an admin
 * calling `PATCH /api/accounts/admin/{accountId}/freeze`.
 *
 * <p><strong>Current Responsibility:</strong> Restricts `freezeType` to `DEBIT_FREEZE` (blocks
 * outgoing debits while allowing credits) or `TOTAL_FREEZE` (full lock), whitelists standard
 * `reasonCode` values via `@Pattern`, and limits free-text `reason` to 255 characters to match
 * `ACCOUNT_STATUS_HISTORY.REASON`.
 *
 * <p><strong>Next Flow:</strong> Validated by `@Valid` in `AccountController.freezeAccount(...)`
 * / `adminFreezeAccount(...)` (errors handled by `GlobalExceptionHandler.handleValidation(...)`),
 * then forwarded to `AccountServiceImpl.applyFreeze(...)`.
 */
public record FreezeAccountRequest(
        @NotBlank(message = "Freeze type is required")
        @Pattern(regexp = "^(DEBIT_FREEZE|TOTAL_FREEZE)$",
                message = "Freeze type must be DEBIT_FREEZE or TOTAL_FREEZE")
        String freezeType,

        @NotBlank(message = "Reason code is required")
        @Pattern(regexp = "^(SUSPECTED_FRAUD|LOST_DEVICE|CUSTOMER_REQUEST|COMPLIANCE_HOLD|COURT_ORDER|KYC_EXPIRED)$",
                message = "Invalid freeze reason code")
        String reasonCode,

        @Size(max = 255, message = "Reason cannot exceed 255 characters")
        String reason
) {}
