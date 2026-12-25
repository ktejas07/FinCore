package com.fincore.otp;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * JPA entity mapped to the {@code OTP_VERIFICATIONS} table storing hashed OTP records.
 *
 * <p><b>Previous Flow:</b> Instantiated and mutated by {@link OtpService} during OTP creation,
 * verification, attempt counting, and consumption.
 *
 * <p><b>Current Responsibility:</b> Tracks each OTP's owner ({@code customerId}), workflow
 * {@code purpose}, BCrypt {@code otpHash}, target {@code destination}, expiry timestamp,
 * brute-force counters ({@code attempts}/{@code maxAttempts}, default 3), and two-stage state
 * ({@code verifiedAt} then {@code usedAt}) to prevent replay attacks.
 *
 * <p><b>Next Flow:</b> Persisted and queried via {@link OtpVerificationRepository} against the
 * {@code OTP_VERIFICATIONS} database table.
 */
@Entity
@Table(name = "OTP_VERIFICATIONS")
public class OtpVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "OTP_ID")
    private Long otpId;

    @Column(name = "CUSTOMER_ID", nullable = false)
    private Long customerId;

    @Column(name = "PURPOSE", nullable = false, length = 40)
    private String purpose;

    @Column(name = "OTP_HASH", nullable = false, length = 255)
    private String otpHash;

    @Column(name = "DESTINATION", nullable = false, length = 150)
    private String destination;

    @Column(name = "EXPIRES_AT", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "ATTEMPTS", nullable = false)
    private int attempts = 0;

    @Column(name = "MAX_ATTEMPTS", nullable = false)
    private int maxAttempts = 3;

    @Column(name = "VERIFIED_AT")
    private LocalDateTime verifiedAt;

    @Column(name = "USED_AT")
    private LocalDateTime usedAt;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    protected OtpVerification() {
    }

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getOtpId() {
        return otpId;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public String getPurpose() {
        return purpose;
    }

    public void setPurpose(String purpose) {
        this.purpose = purpose;
    }

    public String getOtpHash() {
        return otpHash;
    }

    public void setOtpHash(String otpHash) {
        this.otpHash = otpHash;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public int getAttempts() {
        return attempts;
    }

    public void setAttempts(int attempts) {
        this.attempts = attempts;
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public void setVerifiedAt(LocalDateTime verifiedAt) {
        this.verifiedAt = verifiedAt;
    }

    public LocalDateTime getUsedAt() {
        return usedAt;
    }

    public void setUsedAt(LocalDateTime usedAt) {
        this.usedAt = usedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
