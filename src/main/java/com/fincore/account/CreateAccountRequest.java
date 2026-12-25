package com.fincore.account;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Validated request DTO for opening a new bank account (`POST /api/accounts`).
 *
 * <p><strong>Previous Flow:</strong> Submitted by the 3-step `OpenAccountWizard.jsx` component via
 * `accountApi.openBankAccount(...)` after the user completes KYC OTP verification.
 *
 * <p><strong>Current Responsibility:</strong> Uses Jakarta Bean Validation (`@NotBlank`, `@NotNull`,
 * `@DecimalMin`, `@Pattern`, `@Past`, `@AssertTrue`) to fail fast on malformed input—including
 * 10-character PAN format, past date of birth, allowed modes of operation, accepted terms, and
 * non-null `kycOtpId`—before entering business logic. Age (18+), active type/branch, minimum
 * deposit, and OTP consumption are verified afterward in the service layer.
 *
 * <p><strong>Next Flow:</strong> Validated by `@Valid` in `AccountController.openAccount(...)`
 * (invalid bodies become HTTP `400` field errors via `GlobalExceptionHandler.handleValidation(...)`),
 * then passed to `AccountServiceImpl.openAccount(...)`.
 */
public record CreateAccountRequest(

        @NotBlank(message = "Account type is required")
        @Size(max = 20, message = "Account type cannot exceed 20 characters")
        String typeCode,

        @NotBlank(message = "Home branch is required")
        @Size(max = 10, message = "Branch code cannot exceed 10 characters")
        String branchCode,

        @NotNull(message = "Initial deposit is required")
        @DecimalMin(value = "0.00", message = "Initial deposit cannot be negative")
        BigDecimal initialDeposit,

        @NotBlank(message = "PAN number is required")
        @Pattern(
                regexp = "^[A-Za-z]{5}[0-9]{4}[A-Za-z]$",
                message = "Enter a valid 10-character PAN (e.g. ABCDE1234F)"
        )
        String panNumber,

        @NotNull(message = "Date of birth is required")
        @Past(message = "Date of birth must be in the past")
        LocalDate dateOfBirth,

        @NotBlank(message = "Occupation is required")
        @Size(max = 40, message = "Occupation cannot exceed 40 characters")
        String occupation,

        @NotBlank(message = "Mode of operation is required")
        @Pattern(
                regexp = "^(SINGLE|JOINT|EITHER_OR_SURVIVOR)$",
                message = "Mode of operation must be SINGLE, JOINT, or EITHER_OR_SURVIVOR"
        )
        String modeOfOperation,

        @NotBlank(message = "Nominee name is required")
        @Size(max = 100, message = "Nominee name cannot exceed 100 characters")
        String nomineeName,

        @NotBlank(message = "Nominee relationship is required")
        @Size(max = 30, message = "Nominee relationship cannot exceed 30 characters")
        String nomineeRelation,

        @NotNull(message = "KYC OTP verification is required")
        Long kycOtpId,

        @AssertTrue(message = "You must accept the terms and conditions")
        boolean termsAccepted
) {}
