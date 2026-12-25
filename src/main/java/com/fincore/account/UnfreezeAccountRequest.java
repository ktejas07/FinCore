package com.fincore.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Validated request DTO for a customer to lift a self-placed account freeze.
 *
 * <p><strong>Previous Flow:</strong> Sent by the unfreeze modal in `DashboardPage.jsx` via
 * `accountApi.unfreezeBankAccount(...)` (`PATCH /api/accounts/{accountId}/unfreeze`) after the
 * user requests an `ACCOUNT_UNFREEZE` OTP.
 *
 * <p><strong>Current Responsibility:</strong> Requires both the OTP reference ID (`otpId`) and a
 * 6-digit numeric `otpCode` (validated via `@Pattern`) so account reactivation requires step-up
 * authentication, plus an optional `reason` capped at 255 characters.
 *
 * <p><strong>Next Flow:</strong> Validated by `@Valid` in `AccountController.unfreezeAccount(...)`,
 * then passed to `AccountServiceImpl.unfreezeAccount(...)`, which calls
 * `OtpService.verifyAndConsumeOtp(...)`.
 */
public record UnfreezeAccountRequest(
        @NotNull(message = "OTP reference ID is required to unfreeze an account")
        Long otpId,

        @NotBlank(message = "OTP code is required")
        @Pattern(regexp = "^[0-9]{6}$", message = "OTP must be a 6-digit number")
        String otpCode,

        @Size(max = 255, message = "Reason cannot exceed 255 characters")
        String reason
) {}
