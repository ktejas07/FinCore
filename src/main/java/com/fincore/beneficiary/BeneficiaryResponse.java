package com.fincore.beneficiary;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Read-only response DTO returned to clients for beneficiary queries and mutations.
 *
 * <p><b>Previous Flow:</b> Built by {@code BeneficiaryServiceImpl#toResponse} from
 * a {@link Beneficiary} entity.
 *
 * <p><b>Current Responsibility:</b> Exposes safe payee details without leaking raw
 * data — {@code maskedAccountNumber} hides leading digits, {@code effectiveLimitNow}
 * and {@code inCoolingOff} reflect the active 24-hour cooling-off cap, and
 * {@code pendingOtpId} is populated only while status is {@code PENDING_OTP}.
 *
 * <p><b>Next Flow:</b> Serialized to JSON by {@code BeneficiaryController} and
 * consumed by the React frontend via {@code beneficiaryApi.js} ({@code BeneficiariesPage.jsx}).
 */
public record BeneficiaryResponse(
        Long beneficiaryId,
        String beneficiaryType,
        String beneficiaryName,
        String nickname,
        String maskedAccountNumber,
        String ifscCode,
        String bankName,
        BigDecimal dailyTransferLimit,
        BigDecimal coolingLimit,
        BigDecimal effectiveLimitNow,
        boolean inCoolingOff,
        LocalDateTime coolingOffEndsAt,
        String status,
        boolean verified,
        Long pendingOtpId,
        LocalDateTime activatedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}
