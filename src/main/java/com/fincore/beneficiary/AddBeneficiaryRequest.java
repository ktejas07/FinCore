package com.fincore.beneficiary;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/**
 * Request DTO for adding a new internal or external beneficiary (payee).
 *
 * <p><b>Previous Flow:</b> Sent as JSON from the React frontend via
 * {@code beneficiaryApi.js#addBeneficiary} ({@code POST /api/beneficiaries})
 * and received by {@code BeneficiaryController#add} with {@code @Valid}.
 *
 * <p><b>Current Responsibility:</b> Uses a Java {@code record} with Jakarta
 * Bean Validation annotations to reject malformed inputs before business logic
 * runs. Requires entering the account number twice ({@code accountNumber} and
 * {@code confirmAccountNumber}) to catch typos — matching is enforced in the
 * service layer because Bean Validation annotations validate single fields.
 *
 * <p><b>Next Flow:</b> Passed to {@code BeneficiaryService#addBeneficiary}
 * (implemented by {@code BeneficiaryServiceImpl}). Validation failures are
 * caught by {@code GlobalExceptionHandler#handleValidation} (HTTP 400).
 */
public record AddBeneficiaryRequest(
        @NotBlank(message = "Beneficiary type is required")
        @Pattern(regexp = "^(INTERNAL|EXTERNAL)$", message = "Type must be INTERNAL or EXTERNAL")
        String beneficiaryType,

        @NotBlank(message = "Beneficiary name is required")
        @Size(max = 100, message = "Beneficiary name cannot exceed 100 characters")
        String beneficiaryName,

        @Size(max = 40, message = "Nickname cannot exceed 40 characters")
        String nickname,

        // Stored as digits only; confirms the user didn't mistype a digit
        @NotBlank(message = "Account number is required")
        @Pattern(regexp = "^[0-9]{9,20}$", message = "Account number must contain 9 to 20 digits")
        String accountNumber,

        // Must equal accountNumber (checked in BeneficiaryServiceImpl#addBeneficiary)
        @NotBlank(message = "Please confirm the account number")
        String confirmAccountNumber,

        // Optional at DTO level because INTERNAL FinCore accounts auto-fill IFSC and bank name
        @Size(max = 11, message = "IFSC code must be 11 characters")
        String ifscCode,

        @Size(max = 100, message = "Bank name cannot exceed 100 characters")
        String bankName,

        // Optional; defaults to 100,000.00 INR in BeneficiaryServiceImpl if omitted
        @DecimalMin(value = "100.00", message = "Daily transfer limit must be at least 100.00")
        @DecimalMax(value = "1000000.00", message = "Daily transfer limit cannot exceed 10,00,000.00")
        BigDecimal dailyTransferLimit
) {}
