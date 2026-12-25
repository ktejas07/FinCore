
package com.fincore.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request DTO for email-and-password sign-in.
 *
 * <p><b>Previous Flow:</b> Deserialized and validated via {@code @Valid} by
 * {@code AuthController.login(...)} ({@code POST /api/auth/login}, called by
 * {@code authApi.loginCustomer} in {@code frontend/src/api/authApi.js}).</p>
 *
 * <p><b>Current Responsibility:</b> Validates email format/length (max 150) and password presence
 * and max length (72, matching BCrypt's input limit) before authentication runs.</p>
 *
 * <p><b>Next Flow:</b> Credentials are passed to {@code AuthService.authenticate(...)}; validation
 * errors return HTTP 400 via {@code GlobalExceptionHandler}.</p>
 */
public record LoginRequest(

        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid email address")
        @Size(max = 150, message = "Email must not exceed 150 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(max = 72, message = "Password must not exceed 72 characters")
        String password

) {
}
