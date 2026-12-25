package com.fincore.beneficiary;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * JPA entity storing an immutable audit trail entry in {@code BENEFICIARY_AUDIT_LOGS}.
 *
 * <p><b>Previous Flow:</b> Instantiated by {@code BeneficiaryServiceImpl#recordAudit}
 * on every lifecycle event ({@code CREATED}, {@code OTP_CONFIRMED}, {@code UPDATED},
 * {@code ACTIVATED}, {@code DEACTIVATED}, {@code DELETED}).
 *
 * <p><b>Current Responsibility:</b> Records who changed a beneficiary, what action
 * happened, the old and new status, human-readable details, and when it occurred.
 * Exposes no setters (and only a protected no-arg constructor for JPA) so entries
 * remain append-only and cannot be tampered with in code.
 *
 * <p><b>Next Flow:</b> Saved via {@code BeneficiaryAuditLogRepository} into the
 * Oracle {@code BENEFICIARY_AUDIT_LOGS} table (FK to {@code BENEFICIARIES}) and
 * mapped to {@code BeneficiaryAuditResponse} when viewing history.
 */
@Entity
@Table(name = "BENEFICIARY_AUDIT_LOGS")
public class BeneficiaryAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "AUDIT_ID")
    private Long auditId;

    @Column(name = "BENEFICIARY_ID", nullable = false)
    private Long beneficiaryId;

    @Column(name = "CUSTOMER_ID", nullable = false)
    private Long customerId;

    @Column(name = "ACTION", nullable = false, length = 30)
    private String action;

    @Column(name = "OLD_STATUS", length = 20)
    private String oldStatus;

    @Column(name = "NEW_STATUS", nullable = false, length = 20)
    private String newStatus;

    @Column(name = "DETAILS", length = 255)
    private String details;

    @Column(name = "PERFORMED_AT", nullable = false)
    private LocalDateTime performedAt;

    protected BeneficiaryAuditLog() {
    }

    public BeneficiaryAuditLog(
            Long beneficiaryId,
            Long customerId,
            String action,
            String oldStatus,
            String newStatus,
            String details) {
        this.beneficiaryId = beneficiaryId;
        this.customerId = customerId;
        this.action = action;
        this.oldStatus = oldStatus;
        this.newStatus = newStatus;
        this.details = details;
    }

    // Automatically stamp creation time when the audit row is inserted
    @PrePersist
    void prePersist() {
        if (performedAt == null) {
            performedAt = LocalDateTime.now();
        }
    }

    public Long getAuditId() { return auditId; }
    public Long getBeneficiaryId() { return beneficiaryId; }
    public Long getCustomerId() { return customerId; }
    public String getAction() { return action; }
    public String getOldStatus() { return oldStatus; }
    public String getNewStatus() { return newStatus; }
    public String getDetails() { return details; }
    public LocalDateTime getPerformedAt() { return performedAt; }
}
