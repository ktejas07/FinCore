package com.fincore.account;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * JPA entity representing an append-only audit row in `ACCOUNT_STATUS_HISTORY`.
 *
 * <p><strong>Previous Flow:</strong> Created and saved by `AccountServiceImpl.recordStatusChange(...)`
 * whenever an account is opened, frozen, unfrozen, or closed.
 *
 * <p><strong>Current Responsibility:</strong> Captures who changed an account's status
 * (`CHANGED_BY`), the old and new statuses, optional `FREEZE_TYPE` (`DEBIT_FREEZE` / `TOTAL_FREEZE`),
 * `REASON_CODE`, free-text `REASON`, and `CHANGED_AT` timestamp. Only getters are exposed because
 * audit records should remain immutable after creation.
 *
 * <p><strong>Next Flow:</strong> Persisted by `AccountStatusHistoryRepository` into the Oracle
 * `ACCOUNT_STATUS_HISTORY` table and mapped to `AccountStatusHistoryResponse` for
 * `GET /api/accounts/{accountId}/history`.
 */
@Entity
@Table(name = "ACCOUNT_STATUS_HISTORY")
public class AccountStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "HISTORY_ID")
    private Long historyId;

    @Column(name = "ACCOUNT_ID", nullable = false)
    private Long accountId;

    @Column(name = "OLD_STATUS", length = 20)
    private String oldStatus;

    @Column(name = "NEW_STATUS", nullable = false, length = 20)
    private String newStatus;

    @Column(name = "FREEZE_TYPE", length = 20)
    private String freezeType;

    @Column(name = "REASON_CODE", length = 40)
    private String reasonCode;

    @Column(name = "REASON", length = 255)
    private String reason;

    @Column(name = "CHANGED_BY", nullable = false)
    private Long changedBy;

    @Column(name = "CHANGED_AT", nullable = false)
    private LocalDateTime changedAt;

    protected AccountStatusHistory() {
    }

    public AccountStatusHistory(
            Long accountId,
            String oldStatus,
            String newStatus,
            String freezeType,
            String reasonCode,
            String reason,
            Long changedBy) {
        this.accountId = accountId;
        this.oldStatus = oldStatus;
        this.newStatus = newStatus;
        this.freezeType = freezeType;
        this.reasonCode = reasonCode;
        this.reason = reason;
        this.changedBy = changedBy;
    }

    // Ensures the audit timestamp is always populated right before SQL INSERT if not set explicitly.
    @PrePersist
    void prePersist() {
        if (changedAt == null) {
            changedAt = LocalDateTime.now();
        }
    }

    public Long getHistoryId() { return historyId; }
    public Long getAccountId() { return accountId; }
    public String getOldStatus() { return oldStatus; }
    public String getNewStatus() { return newStatus; }
    public String getFreezeType() { return freezeType; }
    public String getReasonCode() { return reasonCode; }
    public String getReason() { return reason; }
    public Long getChangedBy() { return changedBy; }
    public LocalDateTime getChangedAt() { return changedAt; }
}
