package com.fincore.account;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Core JPA entity representing a customer bank account in the Oracle `BANK_ACCOUNTS` table.
 *
 * <p><strong>Previous Flow:</strong> Created in `AccountServiceImpl.openAccount(...)` and loaded
 * by `BankAccountRepository` for both account management and internal beneficiary validation
 * (`BeneficiaryServiceImpl.addBeneficiary(...)`).
 *
 * <p><strong>Current Responsibility:</strong> Stores account ownership (`customerId`), unique
 * 12-digit `accountNumber`, product reference (`@ManyToOne AccountType`), branch/IFSC snapshot,
 * operation mode, KYC details (`panNumber`, `occupation`, `dateOfBirth`, `kycStatus`), nominee,
 * status/freeze metadata (`ACTIVE`/`FROZEN`/`CLOSED`, `DEBIT_FREEZE`/`TOTAL_FREEZE`,
 * `CUSTOMER`/`COMPLIANCE`), and exact `BigDecimal` money columns (`NUMBER(19, 4)` for `balance`
 * and `dailyTransferLimit`). Uses `@Version` for optimistic locking so concurrent updates detect
 * conflicts instead of silently overwriting balances or freeze states.
 *
 * <p><strong>Next Flow:</strong> Persisted to Oracle `BANK_ACCOUNTS` via `BankAccountRepository`
 * and converted to `AccountResponse` (with PAN masked) by `AccountServiceImpl.toResponse(...)`.
 */
@Entity
@Table(name = "BANK_ACCOUNTS")
public class BankAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ACCOUNT_ID")
    private Long accountId;

    @Column(name = "CUSTOMER_ID", nullable = false)
    private Long customerId;

    @Column(name = "ACCOUNT_NUMBER", nullable = false, unique = true, length = 20)
    private String accountNumber;

    // Eagerly loaded because AccountResponse always includes typeCode, displayName, minimumBalance, and interestRate.
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "TYPE_CODE", nullable = false)
    private AccountType accountType;

    @Column(name = "IFSC_CODE", nullable = false, length = 11)
    private String ifscCode = "FINC0001001";

    @Column(name = "BRANCH_CODE", nullable = false, length = 10)
    private String branchCode = "BR1001";

    @Column(name = "BRANCH_NAME", nullable = false, length = 100)
    private String branchName = "Mumbai Main Branch";

    @Column(name = "MODE_OF_OPERATION", nullable = false, length = 30)
    private String modeOfOperation = "SINGLE";

    @Column(name = "DAILY_TRANSFER_LIMIT", nullable = false, precision = 19, scale = 4)
    private BigDecimal dailyTransferLimit = new BigDecimal("100000.0000");

    @Column(name = "NOMINEE_NAME", length = 100)
    private String nomineeName;

    @Column(name = "NOMINEE_RELATION", length = 30)
    private String nomineeRelation;

    @Column(name = "PAN_NUMBER", length = 10)
    private String panNumber;

    @Column(name = "OCCUPATION", length = 40)
    private String occupation;

    @Column(name = "DATE_OF_BIRTH")
    private LocalDate dateOfBirth;

    @Column(name = "KYC_STATUS", nullable = false, length = 20)
    private String kycStatus = "VERIFIED";

    @Column(name = "CURRENCY", nullable = false, length = 3)
    private String currency = "INR";

    @Column(name = "BALANCE", nullable = false, precision = 19, scale = 4)
    private BigDecimal balance = BigDecimal.ZERO;

    @Column(name = "STATUS", nullable = false, length = 20)
    private String status = "ACTIVE";

    @Column(name = "FREEZE_TYPE", length = 20)
    private String freezeType;

    @Column(name = "FREEZE_REASON_CODE", length = 40)
    private String freezeReasonCode;

    @Column(name = "FROZEN_BY_TYPE", length = 20)
    private String frozenByType;

    @Column(name = "FROZEN_BY")
    private Long frozenBy;

    @Column(name = "FROZEN_AT")
    private LocalDateTime frozenAt;

    // Optimistic locking column: JPA increments VERSION on each UPDATE and rejects stale concurrent writes.
    @Version
    @Column(name = "VERSION", nullable = false)
    private Long version = 0L;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_AT", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "CLOSED_AT")
    private LocalDateTime closedAt;

    protected BankAccount() {
    }

    // Populate creation/update timestamps and safe column defaults before the initial SQL INSERT.
    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (status == null) status = "ACTIVE";
        if (currency == null) currency = "INR";
        if (ifscCode == null) ifscCode = "FINC0001001";
        if (balance == null) balance = BigDecimal.ZERO;
    }

    // Automatically refresh UPDATED_AT on every subsequent SQL UPDATE.
    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getAccountId() {
        return accountId;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public void setAccountNumber(String accountNumber) {
        this.accountNumber = accountNumber;
    }

    public AccountType getAccountType() {
        return accountType;
    }

    public void setAccountType(AccountType accountType) {
        this.accountType = accountType;
    }

    public String getIfscCode() {
        return ifscCode;
    }

    public void setIfscCode(String ifscCode) {
        this.ifscCode = ifscCode;
    }

    public String getBranchCode() {
        return branchCode;
    }

    public void setBranchCode(String branchCode) {
        this.branchCode = branchCode;
    }

    public String getBranchName() {
        return branchName;
    }

    public void setBranchName(String branchName) {
        this.branchName = branchName;
    }

    public String getModeOfOperation() {
        return modeOfOperation;
    }

    public void setModeOfOperation(String modeOfOperation) {
        this.modeOfOperation = modeOfOperation;
    }

    public BigDecimal getDailyTransferLimit() {
        return dailyTransferLimit;
    }

    public void setDailyTransferLimit(BigDecimal dailyTransferLimit) {
        this.dailyTransferLimit = dailyTransferLimit;
    }

    public String getNomineeName() {
        return nomineeName;
    }

    public void setNomineeName(String nomineeName) {
        this.nomineeName = nomineeName;
    }

    public String getNomineeRelation() {
        return nomineeRelation;
    }

    public void setNomineeRelation(String nomineeRelation) {
        this.nomineeRelation = nomineeRelation;
    }

    public String getPanNumber() {
        return panNumber;
    }

    public void setPanNumber(String panNumber) {
        this.panNumber = panNumber;
    }

    public String getOccupation() {
        return occupation;
    }

    public void setOccupation(String occupation) {
        this.occupation = occupation;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(LocalDate dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public String getKycStatus() {
        return kycStatus;
    }

    public void setKycStatus(String kycStatus) {
        this.kycStatus = kycStatus;
    }

    public String getCurrency() {
        return currency;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void setBalance(BigDecimal balance) {
        this.balance = balance;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getFreezeType() { return freezeType; }
    public void setFreezeType(String freezeType) { this.freezeType = freezeType; }
    public String getFreezeReasonCode() { return freezeReasonCode; }
    public void setFreezeReasonCode(String freezeReasonCode) { this.freezeReasonCode = freezeReasonCode; }
    public String getFrozenByType() { return frozenByType; }
    public void setFrozenByType(String frozenByType) { this.frozenByType = frozenByType; }
    public Long getFrozenBy() { return frozenBy; }
    public void setFrozenBy(Long frozenBy) { this.frozenBy = frozenBy; }
    public LocalDateTime getFrozenAt() { return frozenAt; }
    public void setFrozenAt(LocalDateTime frozenAt) { this.frozenAt = frozenAt; }

    public Long getVersion() {
        return version;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    public void setClosedAt(LocalDateTime closedAt) {
        this.closedAt = closedAt;
    }
}
