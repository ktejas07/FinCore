package com.fincore.beneficiary;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Request DTO used to confirm and activate a newly added beneficiary via OTP.
 *
 * <p><b>Previous Flow:</b> Sent from the React frontend via
 * {@code beneficiaryApi.js#confirmBeneficiary} ({@code POST /api/beneficiaries/{id}/confirm})
 * to {@code BeneficiaryController#confirm}.
 *
 * <p><b>Current Responsibility:</b> Validates that both the server-issued OTP
 * reference ID and a strictly 6-digit numeric OTP code are provided before
 * calling the OTP verification service.
 *
 * <p><b>Next Flow:</b> Passed to {@code BeneficiaryServiceImpl#confirmBeneficiary},
 * which delegates verification to {@code OtpService#verifyAndConsumeOtp} and
 * starts the 24-hour cooling-off window.
 */
public record ConfirmBeneficiaryRequest(
        @NotNull(message = "OTP reference ID is required")
        Long otpId,

        @NotBlank(message = "OTP code is required")
        @Pattern(regexp = "^[0-9]{6}$", message = "OTP must be a 6-digit number")
        String otpCode
) {}
