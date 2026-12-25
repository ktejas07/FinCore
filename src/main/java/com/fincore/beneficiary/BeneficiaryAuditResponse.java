package com.fincore.beneficiary;

import java.time.LocalDateTime;

/**
 * Read-only response DTO representing a single beneficiary audit history event.
 *
 * <p><b>Previous Flow:</b> Built inside {@code BeneficiaryServiceImpl#getBeneficiaryHistory}
 * from {@link BeneficiaryAuditLog} entities.
 *
 * <p><b>Current Responsibility:</b> Exposes only the safe, UI-facing audit fields
 * (omitting internal {@code customerId} and {@code beneficiaryId} keys) as an
 * immutable Java {@code record}.
 *
 * <p><b>Next Flow:</b> Returned as a JSON list from {@code BeneficiaryController#history}
 * ({@code GET /api/beneficiaries/{beneficiaryId}/history}) to the React frontend
 * via {@code beneficiaryApi.js#fetchBeneficiaryHistory} and {@code BeneficiariesPage.jsx}.
 */
public record BeneficiaryAuditResponse(
        Long auditId,
        String action,
        String oldStatus,
        String newStatus,
        String details,
        LocalDateTime performedAt
) {}
