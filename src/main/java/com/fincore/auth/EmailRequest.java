package com.fincore.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Reusable single-field request DTO carrying a validated email address.
 *
 * <p><b>Previous Flow:</b> Deserialized via {@code @Valid} by
 * {@code AuthController.resendVerification(...)} ({@code POST /api/auth/resend-verification}, from
 * {@code authApi.resendVerification}) and {@code AuthController.forgotPassword(...)}
 * ({@code POST /api/auth/forgot-password}, from {@code authApi.forgotPassword}).</p>
 *
 * <p><b>Current Responsibility:</b> Ensures the email is non-blank, syntactically valid, and at most
 * 150 characters (matching the DB column limit).</p>
 *
 * <p><b>Next Flow:</b> Passed to {@code AuthService.resendRegistrationVerification(...)} or
 * {@code AuthService.initiatePasswordReset(...)}; invalid payloads yield HTTP 400 via
 * {@code GlobalExceptionHandler}.</p>
 */
public record EmailRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid email address")
        @Size(max = 150, message = "Email must not exceed 150 characters")
        String email
) {}
