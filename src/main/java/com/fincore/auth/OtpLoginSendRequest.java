package com.fincore.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request DTO to initiate passwordless OTP sign-in.
 *
 * <p><b>Previous Flow:</b> Deserialized and validated via {@code @Valid} by
 * {@code AuthController.sendLoginOtp(...)} ({@code POST /api/auth/login/otp/send}, called by
 * {@code authApi.sendLoginOtp} in {@code frontend/src/api/authApi.js}).</p>
 *
 * <p><b>Current Responsibility:</b> Validates that {@code identifier} (either email address or mobile
 * number) is non-blank and within 150 characters.</p>
 *
 * <p><b>Next Flow:</b> Passed to {@code AuthService.sendLoginOtp(...)}; invalid payloads yield
 * HTTP 400 via {@code GlobalExceptionHandler}.</p>
 */
public record OtpLoginSendRequest(
        @NotBlank(message = "Email or mobile number is required")
        @Size(max = 150, message = "Identifier cannot exceed 150 characters")
        String identifier
) {}
