package com.fincore.account;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Outgoing DTO representing a single bank account returned to API clients.
 *
 * <p><strong>Previous Flow:</strong> Built by `AccountServiceImpl.toResponse(BankAccount)` and
 * returned directly (or inside `AccountSummaryResponse`) by `AccountController`.
 *
 * <p><strong>Current Responsibility:</strong> Exposes account metadata, branch/IFSC details,
 * freeze state, lifecycle timestamps, and `BigDecimal` money values scaled to 2 decimal places
 * (avoiding floating-point inaccuracy). Uses `maskedPan` (`XXXXXX` + last 4 chars) instead of the
 * full `PAN_NUMBER` so sensitive KYC data is not leaked in responses. As a Java `record`, it is
 * immutable and cleanly decouples the API contract from the JPA entity `BankAccount`.
 *
 * <p><strong>Next Flow:</strong> Serialized to JSON by Spring MVC and consumed by
 * `DashboardPage.jsx` / `OpenAccountWizard.jsx` via `accountApi.js`.
 */
public record AccountResponse(
        Long accountId,
        String accountNumber,
        String typeCode,
        String typeName,
        String branchCode,
        String branchName,
        String ifscCode,
        String currency,
        BigDecimal balance,
        BigDecimal minimumBalance,
        BigDecimal interestRate,
        BigDecimal dailyTransferLimit,
        String modeOfOperation,
        String nomineeName,
        String nomineeRelation,
        String maskedPan,
        String occupation,
        String kycStatus,
        String status,
        String freezeType,
        String freezeReasonCode,
        String frozenByType,
        LocalDateTime frozenAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        LocalDateTime closedAt
) {}
