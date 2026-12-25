package com.fincore.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Container class grouping immutable Java {@code record} DTOs for customer profile
 * viewing, KYC updates, and two-step OTP-verified email/mobile changes.
 *
 * <p><b>Previous Flow:</b> Request records arrive as JSON from React's
 * {@code profileApi.js} ({@code ProfilePage.jsx}) into {@link CustomerController}.
 *
 * <p><b>Current Responsibility:</b> Centralizes Jakarta Bean Validation rules for
 * profile updates and OTP change steps, and ensures responses expose only masked
 * PAN/Aadhaar values rather than raw KYC numbers.
 *
 * <p><b>Next Flow:</b> Passed to and returned from {@link CustomerService} (with
 * {@code CustomerProfileResponse} serialized back to {@code ProfilePage.jsx}).
 * Invalid payloads trigger {@code GlobalExceptionHandler#handleValidation} (HTTP 400).
 */
public class CustomerDtos {

    // Profile response with maskedPan/maskedAadhaar so raw KYC IDs never leave the backend
    public record CustomerProfileResponse(
            Long customerId,
            String fullName,
            String email,
            boolean emailVerified,
            String mobileNumber,
            boolean mobileVerified,
            String maskedPan,
            String maskedAadhaar,
            String accountStatus,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {}

    // PAN/Aadhaar allow empty string ("^$|...") so customers can update only their name
    public record UpdateProfileRequest(
            @NotBlank(message = "Full name is required")
            @Size(max = 100, message = "Full name cannot exceed 100 characters")
            String fullName,

            @Pattern(
                regexp = "^$|^[A-Za-z]{5}[0-9]{4}[A-Za-z]$",
                message = "Enter a valid 10-character PAN (e.g. ABCDE1234F)"
            )
            String panNumber,

            @Pattern(
                regexp = "^$|^[0-9]{12}$",
                message = "Aadhaar number must be exactly 12 digits"
            )
            String aadhaarNumber
    ) {}

    public record RequestEmailChangeDto(
            @NotBlank(message = "New email is required")
            @Email(message = "Enter a valid email address")
            @Size(max = 150)
            String newEmail
    ) {}

    public record ConfirmEmailChangeDto(
            @NotNull(message = "OTP reference ID is required")
            Long otpId,

            @NotBlank(message = "OTP code is required")
            @Pattern(regexp = "^[0-9]{6}$", message = "OTP must be 6 digits")
            String otpCode
    ) {}

    public record RequestMobileChangeDto(
            @NotBlank(message = "New mobile number is required")
            @Pattern(regexp = "^[0-9]{10,15}$", message = "Mobile number must contain 10 to 15 digits")
            String newMobileNumber
    ) {}

    public record ConfirmMobileChangeDto(
            @NotNull(message = "OTP reference ID is required")
            Long otpId,

            @NotBlank(message = "OTP code is required")
            @Pattern(regexp = "^[0-9]{6}$", message = "OTP must be 6 digits")
            String otpCode
    ) {}
}
