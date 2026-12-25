package com.fincore.otp;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Immutable request DTO for verifying a 6-digit OTP code.
 *
 * <p><b>Previous Flow:</b> Deserialized from JSON and validated with {@code @Valid} by
 * {@link OtpController#verifyKycOtp}; also constructed internally by {@link OtpService} inside
 * {@code verifyAndConsumeOtp} and {@code verifyAndConsumeOtpReturnDestination}.
 *
 * <p><b>Current Responsibility:</b> Enforces Bean Validation constraints (non-null {@code otpId}
 * and strictly 6 numeric digits for {@code otpCode}) before service logic executes.
 *
 * <p><b>Next Flow:</b> Passed to {@link OtpService#verifyOtp} (validation errors are mapped to
 * HTTP {@code 400} by {@code GlobalExceptionHandler#handleValidation}).
 */
public record OtpVerifyRequest(
        @NotNull(message = "OTP reference ID is required")
        Long otpId,

        @NotBlank(message = "OTP code is required")
        @Pattern(regexp = "^[0-9]{6}$", message = "OTP must be a 6-digit number")
        String otpCode
) {}
