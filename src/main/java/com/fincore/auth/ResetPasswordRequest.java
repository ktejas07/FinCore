package com.fincore.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request DTO to complete a forgotten-password reset using an OTP.
 *
 * <p><b>Previous Flow:</b> Deserialized and validated via {@code @Valid} by
 * {@code AuthController.resetPassword(...)} ({@code POST /api/auth/reset-password}, called by
 * {@code authApi.resetPassword} in {@code frontend/src/api/authApi.js}).</p>
 *
 * <p><b>Current Responsibility:</b> Validates the account email, {@code otpId}, 6-digit
 * {@code otpCode}, and {@code newPassword} complexity (12–72 chars with uppercase, lowercase, digit,
 * and special character, respecting BCrypt's 72-byte limit).</p>
 *
 * <p><b>Next Flow:</b> Passed to {@code AuthService.resetPassword(...)}; validation errors return
 * HTTP 400 via {@code GlobalExceptionHandler}.</p>
 */
public record ResetPasswordRequest(
        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid email address")
        @Size(max = 150)
        String email,

        @NotNull(message = "OTP reference ID is required")
        Long otpId,

        @NotBlank(message = "OTP code is required")
        @Pattern(regexp = "^[0-9]{6}$", message = "OTP must be a 6-digit number")
        String otpCode,

        @NotBlank(message = "New password is required")
        @Size(min = 12, max = 72, message = "Password must be between 12 and 72 characters")
        @Pattern(
            regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{12,72}$",
            message = "Password must include uppercase, lowercase, a number, and a special character"
        )
        String newPassword
) {}
