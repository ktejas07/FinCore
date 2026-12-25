package com.fincore.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request DTO for verifying a newly registered customer's email address with an OTP.
 *
 * <p><b>Previous Flow:</b> Deserialized and validated via {@code @Valid} by
 * {@code AuthController.verifyRegistration(...)} ({@code POST /api/auth/verify-registration}, called
 * by {@code authApi.verifyRegistration} in {@code frontend/src/api/authApi.js}).</p>
 *
 * <p><b>Current Responsibility:</b> Validates email format/length (max 150), non-null {@code otpId},
 * and exact 6-digit numeric {@code otpCode} before activating the account.</p>
 *
 * <p><b>Next Flow:</b> Passed to {@code AuthService.verifyRegistrationEmail(...)}; invalid payloads
 * return HTTP 400 via {@code GlobalExceptionHandler}.</p>
 */
public record VerifyRegistrationRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid email address")
        @Size(max = 150)
        String email,

        @NotNull(message = "OTP reference ID is required")
        Long otpId,

        @NotBlank(message = "OTP code is required")
        @Pattern(regexp = "^[0-9]{6}$", message = "OTP must be a 6-digit number")
        String otpCode
) {}
