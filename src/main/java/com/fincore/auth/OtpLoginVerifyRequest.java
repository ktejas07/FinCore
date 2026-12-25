package com.fincore.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request DTO to complete OTP-based sign-in.
 *
 * <p><b>Previous Flow:</b> Deserialized and validated via {@code @Valid} by
 * {@code AuthController.verifyLoginOtp(...)} ({@code POST /api/auth/login/otp/verify}, called by
 * {@code authApi.verifyLoginOtp} in {@code frontend/src/api/authApi.js}).</p>
 *
 * <p><b>Current Responsibility:</b> Requires the email/mobile {@code identifier}, the {@code otpId}
 * returned by {@code /login/otp/send}, and an exact 6-digit numeric {@code otpCode}.</p>
 *
 * <p><b>Next Flow:</b> Passed to {@code AuthService.authenticateWithOtp(...)}; validation failures
 * return HTTP 400 via {@code GlobalExceptionHandler}.</p>
 */
public record OtpLoginVerifyRequest(
        @NotBlank(message = "Email or mobile number is required")
        @Size(max = 150)
        String identifier,

        @NotNull(message = "OTP reference ID is required")
        Long otpId,

        @NotBlank(message = "OTP code is required")
        @Pattern(regexp = "^[0-9]{6}$", message = "OTP must be a 6-digit number")
        String otpCode
) {}
