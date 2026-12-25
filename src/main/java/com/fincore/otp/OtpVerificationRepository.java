package com.fincore.otp;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Spring Data JPA repository for the {@code OTP_VERIFICATIONS} table.
 *
 * <p><b>Previous Flow:</b> Injected into and called by {@link OtpService}.
 *
 * <p><b>Current Responsibility:</b> Uses Spring Data derived query methods so Spring generates
 * parameterized SQL automatically for ownership-scoped OTP lookup, cooldown checks, and
 * hourly rate-limit counting.
 *
 * <p><b>Next Flow:</b> Executes SQL queries against the {@code OTP_VERIFICATIONS} table via
 * Hibernate/JPA and returns {@link OtpVerification} entities (or counts).
 */
public interface OtpVerificationRepository extends JpaRepository<OtpVerification, Long> {

    // Scopes lookup by otpId + customerId + purpose to prevent cross-user or cross-flow OTP reuse.
    Optional<OtpVerification> findByOtpIdAndCustomerIdAndPurpose(Long otpId, Long customerId, String purpose);

    // Fetches the newest OTP for a customer and purpose to enforce the 30-second resend cooldown.
    Optional<OtpVerification> findTopByCustomerIdAndPurposeOrderByCreatedAtDesc(Long customerId, String purpose);

    // Counts OTPs sent within the trailing hour to enforce the per-purpose hourly cap (5/hour).
    long countByCustomerIdAndPurposeAndCreatedAtAfter(Long customerId, String purpose, LocalDateTime since);
}
