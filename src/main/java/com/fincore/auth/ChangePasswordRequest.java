package com.fincore.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request DTO for changing an authenticated customer's password.
 *
 * <p><b>Previous Flow:</b> Deserialized and validated via {@code @Valid} by
 * {@code AuthController.changePassword(...)} ({@code POST /api/auth/change-password}, called by
 * {@code authApi.changePassword} in {@code frontend/src/api/authApi.js}).</p>
 *
 * <p><b>Current Responsibility:</b> Enforces BCrypt's 72-byte/character ceiling ({@code @Size(max = 72)})
 * and strong password complexity (12–72 chars with upper, lower, digit, and special character) before
 * business logic runs.</p>
 *
 * <p><b>Next Flow:</b> Fields are passed to {@code AuthService.changePassword(...)}; validation
 * failures are returned as HTTP 400 by {@code GlobalExceptionHandler}.</p>
 */
public record ChangePasswordRequest(
        @NotBlank(message = "Current password is required")
        @Size(max = 72)
        String currentPassword,

        @NotBlank(message = "New password is required")
        @Size(min = 12, max = 72, message = "Password must be between 12 and 72 characters")
        @Pattern(
            regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{12,72}$",
            message = "Password must include uppercase, lowercase, a number, and a special character"
        )
        String newPassword
) {}
