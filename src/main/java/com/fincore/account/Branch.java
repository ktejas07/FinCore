package com.fincore.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * JPA lookup entity mapping the Oracle `BRANCHES` table of FinCore home branches.
 *
 * <p><strong>Previous Flow:</strong> Seeded via SQL (`module3_realistic_account_opening.sql`) and
 * queried by `BranchRepository` during onboarding dropdown loading and account creation.
 *
 * <p><strong>Current Responsibility:</strong> Read-only reference entity storing branch code,
 * name, unique 11-character `IFSC_CODE`, city, state, and `IS_ACTIVE` flag (`1` = active).
 *
 * <p><strong>Next Flow:</strong> Mapped to `BranchResponse` for `GET /api/accounts/branches`, or
 * snapshotted (code, name, IFSC) onto `BankAccount` in `AccountServiceImpl.openAccount(...)`.
 */
@Entity
@Table(name = "BRANCHES")
public class Branch {

    @Id
    @Column(name = "BRANCH_CODE", length = 10)
    private String branchCode;

    @Column(name = "BRANCH_NAME", nullable = false, length = 100)
    private String branchName;

    @Column(name = "IFSC_CODE", nullable = false, unique = true, length = 11)
    private String ifscCode;

    @Column(name = "CITY", nullable = false, length = 60)
    private String city;

    @Column(name = "STATE", nullable = false, length = 60)
    private String state;

    @Column(name = "IS_ACTIVE", nullable = false)
    private Integer active = 1;

    protected Branch() {
    }

    public String getBranchCode() {
        return branchCode;
    }

    public String getBranchName() {
        return branchName;
    }

    public String getIfscCode() {
        return ifscCode;
    }

    public String getCity() {
        return city;
    }

    public String getState() {
        return state;
    }

    public boolean isActive() {
        return active != null && active == 1;
    }
}
