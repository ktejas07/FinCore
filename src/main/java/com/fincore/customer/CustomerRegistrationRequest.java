package com.fincore.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request DTO for new customer self-registration.
 *
 * <p><b>Previous Flow:</b> Sent as JSON from {@code RegisterPage.jsx} via
 * {@code authApi.js#registerCustomer} to {@code POST /api/customers/register}
 * ({@code CustomerController#registerCustomer}).
 *
 * <p><b>Current Responsibility:</b> Validates required onboarding fields before
 * creating any database record: email format, strong password policy (12-72 chars
 * matching BCrypt's 72-byte limit, with upper/lower/digit/special), 10-15 digit
 * mobile number, 10-char Indian PAN, and 12-digit Aadhaar number.
 *
 * <p><b>Next Flow:</b> Passed to {@code CustomerService#registerCustomer}. Validation
 * errors are formatted by {@code GlobalExceptionHandler#handleValidation} (HTTP 400).
 */
public record CustomerRegistrationRequest(

        @NotBlank(message = "Full name is required")
        @Size(max = 100, message = "Full name cannot exceed 100 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Enter a valid email address")
        @Size(max = 150, message = "Email cannot exceed 150 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 12, max = 72,
              message = "Password must be between 12 and 72 characters")
        @Pattern(
            regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{12,72}$",
            message = "Password must include uppercase, lowercase, a number, and a special character"
        )
        String password,

        @NotBlank(message = "Mobile number is required")
        @Pattern(
            regexp = "^[0-9]{10,15}$",
            message = "Mobile number must contain 10 to 15 digits"
        )
        String mobileNumber,

        @NotBlank(message = "PAN number is required")
        @Pattern(
            regexp = "^[A-Za-z]{5}[0-9]{4}[A-Za-z]$",
            message = "Enter a valid 10-character PAN (e.g. ABCDE1234F)"
        )
        String panNumber,

        @NotBlank(message = "Aadhaar number is required")
        @Pattern(
            regexp = "^[0-9]{12}$",
            message = "Aadhaar number must be exactly 12 digits"
        )
        String aadhaarNumber

) {}
