

	

package com.fincore.customer;

import jakarta.persistence.*;
import java.time.LocalDateTime;


/**
 * JPA entity representing a registered FinCore customer in the {@code CUSTOMERS} table.
 *
 * <p><b>Previous Flow:</b> Created by {@code CustomerService#registerCustomer} and
 * queried/updated via {@code CustomerRepository} from {@code CustomerService},
 * {@code AuthService}, {@code LoginAttemptService}, {@code OtpService},
 * {@code NotificationService}, and {@code AccountServiceImpl}.
 *
 * <p><b>Current Responsibility:</b> Holds identity, KYC, verification, and account
 * lockout state:
 * <ul>
 *   <li>Starts in {@code PENDING_VERIFICATION} with {@code emailVerified = 0} and
 *       {@code mobileVerified = 0} until OTP verification activates the account.</li>
 *   <li>Stores sensitive Aadhaar as a one-way 64-char SHA-256 hex digest
 *       ({@code aadhaarHash}) for uniqueness checks plus {@code aadhaarLast4} for
 *       masked display — never storing the raw 12-digit Aadhaar number.</li>
 *   <li>Tracks {@code failedLoginAttempts} and {@code lockedUntil} for atomic
 *       brute-force login lockout.</li>
 * </ul>
 *
 * <p><b>Next Flow:</b> Mapped to the Oracle {@code CUSTOMERS} table (extended by
 * {@code module1_profile_kyc.sql} and {@code module2_auth_hardening.sql}), referenced
 * by {@code BANK_ACCOUNTS}, {@code CUSTOMER_ROLES}, {@code REFRESH_TOKENS},
 * {@code OTP_VERIFICATIONS}, and notification tables.
 */
@Entity
@Table(name = "CUSTOMERS")
public class Customer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "CUSTOMER_ID")
    private Long customerId;

    @Column(name = "FULL_NAME", nullable = false, length = 100)
    private String fullName;

    @Column(name = "EMAIL", nullable = false, unique = true, length = 150)
    private String email;

    @Column(name = "PASSWORD_HASH", nullable = false, length = 255)
    private String passwordHash;

    @Column(name = "MOBILE_NUMBER", length = 15)
    private String mobileNumber;

    // Starts unverified until email OTP confirmation flips status to ACTIVE in AuthService
    @Column(name = "ACCOUNT_STATUS", nullable = false, length = 20)
    private String accountStatus = "PENDING_VERIFICATION";

    // Stored as 0/1 NUMBER(1) in Oracle rather than BOOLEAN
    @Column(name = "EMAIL_VERIFIED", nullable = false)
    private Integer emailVerified = 0;

    @Column(name = "MOBILE_VERIFIED", nullable = false)
    private Integer mobileVerified = 0;

    @Column(name = "PAN_NUMBER", length = 10)
    private String panNumber;

    // One-way SHA-256 hex hash of the 12-digit Aadhaar for uniqueness without storing raw Aadhaar
    @Column(name = "AADHAAR_HASH", length = 64)
    private String aadhaarHash;

    // Last 4 digits kept only to render masked UI values like XXXX-XXXX-1234
    @Column(name = "AADHAAR_LAST4", length = 4)
    private String aadhaarLast4;

    @Column(name = "PASSWORD_CHANGED_AT")
    private LocalDateTime passwordChangedAt;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_AT", nullable = false)
    private LocalDateTime updatedAt;
    
    // Updated atomically by CustomerRepository#recordFailedLogin / resetFailedLogins / clearExpiredLock
    @Column(name = "FAILED_LOGIN_ATTEMPTS", nullable = false)
    private int failedLoginAttempts = 0;

    // Non-null timestamp until which login attempts are blocked after 5 consecutive failures
    @Column(name = "LOCKED_UNTIL")
    private LocalDateTime lockedUntil;

    protected Customer() {
    }

    // Initialize timestamps and safe unverified defaults before the first INSERT
    @PrePersist
    void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (updatedAt == null) {
            updatedAt = now;
        }
        if (accountStatus == null) {
            accountStatus = "PENDING_VERIFICATION";
        }
        if (emailVerified == null) {
            emailVerified = 0;
        }
    }

    // Automatically bump UPDATED_AT on every Hibernate UPDATE
    @PreUpdate
    void preUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getCustomerId() {
        return customerId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getMobileNumber() {
        return mobileNumber;
    }

    public void setMobileNumber(String mobileNumber) {
        this.mobileNumber = mobileNumber;
    }

    public String getAccountStatus() {
        return accountStatus;
    }

    public void setAccountStatus(String accountStatus) {
        this.accountStatus = accountStatus;
    }

    public boolean isEmailVerified() {
        return emailVerified != null && emailVerified == 1;
    }

    public void setEmailVerified(boolean verified) {
        this.emailVerified = verified ? 1 : 0;
    }

    public boolean isMobileVerified() {
        return mobileVerified != null && mobileVerified == 1;
    }

    public void setMobileVerified(boolean verified) {
        this.mobileVerified = verified ? 1 : 0;
    }

    public String getPanNumber() { return panNumber; }
    public void setPanNumber(String panNumber) { this.panNumber = panNumber; }
    public String getAadhaarHash() { return aadhaarHash; }
    public void setAadhaarHash(String aadhaarHash) { this.aadhaarHash = aadhaarHash; }
    public String getAadhaarLast4() { return aadhaarLast4; }
    public void setAadhaarLast4(String aadhaarLast4) { this.aadhaarLast4 = aadhaarLast4; }

    public LocalDateTime getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public void setPasswordChangedAt(LocalDateTime passwordChangedAt) {
        this.passwordChangedAt = passwordChangedAt;
    }
    
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
    
    public int getFailedLoginAttempts() {
        return failedLoginAttempts;
    }

    public void setFailedLoginAttempts(int failedLoginAttempts) {
        this.failedLoginAttempts = failedLoginAttempts;
    }

    public LocalDateTime getLockedUntil() {
        return lockedUntil;
    }

    public void setLockedUntil(LocalDateTime lockedUntil) {
        this.lockedUntil = lockedUntil;
    }
}



