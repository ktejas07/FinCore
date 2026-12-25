package com.fincore.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/**
 * JPA lookup entity mapping the Oracle `ACCOUNT_TYPES` catalog table (e.g., `SAVINGS`, `CURRENT`).
 *
 * <p><strong>Previous Flow:</strong> Seeded via SQL (`module3_bank_accounts.sql`) and loaded by
 * `AccountTypeRepository` during catalog listing and account opening.
 *
 * <p><strong>Current Responsibility:</strong> Read-only reference data defining each product's
 * display name, `MINIMUM_BALANCE` (`NUMBER(19, 4)` via `BigDecimal` for exact currency rules),
 * `INTEREST_RATE` (`NUMBER(5, 2)`), and `IS_ACTIVE` flag (`1` = active, `0` = inactive). Referenced
 * by `BankAccount` via `@ManyToOne`.
 *
 * <p><strong>Next Flow:</strong> Mapped to `AccountTypeResponse` in
 * `AccountServiceImpl.getActiveAccountTypes()`, or validated during `openAccount(...)` and
 * attached to newly created `BankAccount` rows.
 */
@Entity
@Table(name = "ACCOUNT_TYPES")
public class AccountType {

    @Id
    @Column(name = "TYPE_CODE", length = 20)
    private String typeCode;

    @Column(name = "DISPLAY_NAME", nullable = false, length = 60)
    private String displayName;

    @Column(name = "MINIMUM_BALANCE", nullable = false, precision = 19, scale = 4)
    private BigDecimal minimumBalance;

    @Column(name = "INTEREST_RATE", nullable = false, precision = 5, scale = 2)
    private BigDecimal interestRate;

    @Column(name = "IS_ACTIVE", nullable = false)
    private Integer active = 1;

    protected AccountType() {
    }

    public String getTypeCode() {
        return typeCode;
    }

    public String getDisplayName() {
        return displayName;
    }

    public BigDecimal getMinimumBalance() {
        return minimumBalance;
    }

    public BigDecimal getInterestRate() {
        return interestRate;
    }

    public boolean isActive() {
        return active != null && active == 1;
    }
}
