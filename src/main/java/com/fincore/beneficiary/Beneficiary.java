package com.fincore.beneficiary;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * JPA entity representing a saved transfer payee in the {@code BENEFICIARIES} table.
 *
 * <p><b>Previous Flow:</b> Created, loaded, and mutated by
 * {@code BeneficiaryServiceImpl} through {@code BeneficiaryRepository}.
 *
 * <p><b>Current Responsibility:</b> Stores payee account details, lifecycle
 * status ({@code PENDING_OTP}, {@code ACTIVE}, {@code INACTIVE}, {@code DELETED}),
 * OTP verification link, and transfer limit controls:
 * <ul>
 *   <li><b>24-hour cooling-off limit:</b> Newly activated payees are capped at
 *       {@code coolingLimit} (default 50,000 INR) until {@code coolingOffEndsAt}
 *       to limit fraud damage if an account is compromised.</li>
 *   <li><b>Soft delete:</b> Deleting sets {@code status = "DELETED"} and
 *       {@code deletedAt} instead of dropping the row, preserving audit history.
 *       An Oracle function-based unique index ({@code UK_BENEF_CUST_ACCT_ACTIVE})
 *       ignores {@code DELETED} rows so the customer can re-add the same payee later.</li>
 *   <li><b>Optimistic locking ({@code @Version}):</b> Hibernate checks and increments
 *       {@code VERSION} on updates to prevent concurrent requests from silently
 *       overwriting each other's status or limit changes.</li>
 * </ul>
 *
 * <p><b>Next Flow:</b> Persisted to the Oracle {@code BENEFICIARIES} table
 * (see {@code module4_beneficiaries.sql}), with {@code CUSTOMER_ID} referencing
 * {@code CUSTOMERS} and {@code OTP_ID} referencing {@code OTP_VERIFICATIONS}.
 */
@Entity
@Table(name = "BENEFICIARIES")
public class Beneficiary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "BENEFICIARY_ID")
    private Long beneficiaryId;

    @Column(name = "CUSTOMER_ID", nullable = false)
    private Long customerId;

    @Column(name = "BENEFICIARY_TYPE", nullable = false, length = 20)
    private String beneficiaryType;

    @Column(name = "BENEFICIARY_NAME", nullable = false, length = 100)
    private String beneficiaryName;

    @Column(name = "NICKNAME", length = 40)
    private String nickname;

    @Column(name = "ACCOUNT_NUMBER", nullable = false, length = 20)
    private String accountNumber;

    @Column(name = "IFSC_CODE", nullable = false, length = 11)
    private String ifscCode;

    @Column(name = "BANK_NAME", nullable = false, length = 100)
    private String bankName;

    // Default daily cap after the 24-hour cooling-off window ends
    @Column(name = "DAILY_TRANSFER_LIMIT", nullable = false, precision = 19, scale = 4)
    private BigDecimal dailyTransferLimit = new BigDecimal("100000.0000");

    // Lower safety cap applied during the first 24 hours after OTP activation
    @Column(name = "COOLING_LIMIT", nullable = false, precision = 19, scale = 4)
    private BigDecimal coolingLimit = new BigDecimal("50000.0000");

    // Lifecycle state: PENDING_OTP -> ACTIVE <-> INACTIVE, or soft-deleted as DELETED
    @Column(name = "STATUS", nullable = false, length = 20)
    private String status = "PENDING_OTP";

    // Stored as 0/1 NUMBER(1) in Oracle rather than BOOLEAN for schema compatibility
    @Column(name = "IS_VERIFIED", nullable = false)
    private Integer verified = 0;

    @Column(name = "OTP_ID")
    private Long otpId;

    @Column(name = "ACTIVATED_AT")
    private LocalDateTime activatedAt;

    // Transfers are capped at coolingLimit until this timestamp passes
    @Column(name = "COOLING_OFF_ENDS_AT")
    private LocalDateTime coolingOffEndsAt;

    // Non-null when soft-deleted; row stays in DB for audit history while UK index ignores it
    @Column(name = "DELETED_AT")
    private LocalDateTime deletedAt;

    // Optimistic locking counter incremented automatically by Hibernate on every update
    @Version
    @Column(name = "VERSION", nullable = false)
    private Long version = 0L;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_AT", nullable = false)
    private LocalDateTime updatedAt;

    protected Beneficiary() {
    }

    // Populate timestamps and safe initial defaults before the first INSERT
    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (status == null) status = "PENDING_OTP";
        if (verified == null) verified = 0;
    }

    // Keep UPDATED_AT in sync on every Hibernate UPDATE
    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getBeneficiaryId() { return beneficiaryId; }
    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
    public String getBeneficiaryType() { return beneficiaryType; }
    public void setBeneficiaryType(String beneficiaryType) { this.beneficiaryType = beneficiaryType; }
    public String getBeneficiaryName() { return beneficiaryName; }
    public void setBeneficiaryName(String beneficiaryName) { this.beneficiaryName = beneficiaryName; }
    public String getNickname() { return nickname; }
    public void setNickname(String nickname) { this.nickname = nickname; }
    public String getAccountNumber() { return accountNumber; }
    public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }
    public String getIfscCode() { return ifscCode; }
    public void setIfscCode(String ifscCode) { this.ifscCode = ifscCode; }
    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }
    public BigDecimal getDailyTransferLimit() { return dailyTransferLimit; }
    public void setDailyTransferLimit(BigDecimal dailyTransferLimit) { this.dailyTransferLimit = dailyTransferLimit; }
    public BigDecimal getCoolingLimit() { return coolingLimit; }
    public void setCoolingLimit(BigDecimal coolingLimit) { this.coolingLimit = coolingLimit; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isVerified() { return verified != null && verified == 1; }
    public void setVerified(boolean verified) { this.verified = verified ? 1 : 0; }
    public Long getOtpId() { return otpId; }
    public void setOtpId(Long otpId) { this.otpId = otpId; }
    public LocalDateTime getActivatedAt() { return activatedAt; }
    public void setActivatedAt(LocalDateTime activatedAt) { this.activatedAt = activatedAt; }
    public LocalDateTime getCoolingOffEndsAt() { return coolingOffEndsAt; }
    public void setCoolingOffEndsAt(LocalDateTime coolingOffEndsAt) { this.coolingOffEndsAt = coolingOffEndsAt; }
    public LocalDateTime getDeletedAt() { return deletedAt; }
    public void setDeletedAt(LocalDateTime deletedAt) { this.deletedAt = deletedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
