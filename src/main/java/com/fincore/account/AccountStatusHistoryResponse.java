package com.fincore.account;

import java.time.LocalDateTime;

/**
 * Outgoing DTO for a single account status-change audit entry.
 *
 * <p><strong>Previous Flow:</strong> Constructed inside `AccountServiceImpl.getAccountHistory(...)`
 * from `AccountStatusHistory` entities and returned by `AccountController.getAccountHistory(...)`.
 *
 * <p><strong>Current Responsibility:</strong> Immutable Java `record` exposing the status transition,
 * freeze type, reason code/text, acting user ID (`changedBy`), and timestamp without exposing the
 * JPA entity directly.
 *
 * <p><strong>Next Flow:</strong> Serialized as a JSON array for `GET /api/accounts/{accountId}/history`
 * and displayed in the history modal in `DashboardPage.jsx`.
 */
public record AccountStatusHistoryResponse(
        Long historyId,
        String oldStatus,
        String newStatus,
        String freezeType,
        String reasonCode,
        String reason,
        Long changedBy,
        LocalDateTime changedAt
) {}
