package com.fincore.beneficiary;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Request DTO for editing a beneficiary's nickname and daily transfer limit.
 *
 * <p><b>Previous Flow:</b> Designed for {@code PUT /api/beneficiaries/{beneficiaryId}}
 * via {@code beneficiaryApi.js#updateBeneficiary} and received by
 * {@code BeneficiaryController#update} (note: exported in {@code beneficiaryApi.js},
 * though not currently imported in {@code BeneficiariesPage.jsx}).
 *
 * <p><b>Current Responsibility:</b> Restricts editable fields to {@code nickname}
 * and {@code dailyTransferLimit} (100.00 to 1,000,000.00 INR). Account number and
 * IFSC cannot be edited here — changing destination details requires adding and
 * OTP-verifying a new beneficiary for security.
 *
 * <p><b>Next Flow:</b> Passed to {@code BeneficiaryServiceImpl#updateBeneficiary},
 * which also clamps {@code coolingLimit} downward if the new daily limit is lower.
 */
public record UpdateBeneficiaryRequest(
        @Size(max = 40, message = "Nickname cannot exceed 40 characters")
        String nickname,

        @NotNull(message = "Daily transfer limit is required")
        @DecimalMin(value = "100.00", message = "Daily transfer limit must be at least 100.00")
        @DecimalMax(value = "1000000.00", message = "Daily transfer limit cannot exceed 10,00,000.00")
        BigDecimal dailyTransferLimit
) {}
