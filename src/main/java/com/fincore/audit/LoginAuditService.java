
package com.fincore.audit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Service that writes login audit records in an isolated database transaction.
 *
 * <p><b>Previous Flow:</b> Called by {@code AuthService.audit(...)} during password login
 * ({@code authenticate}) and OTP login ({@code authenticateWithOtp}), and tested in
 * {@code LoginAuditServiceTest}.</p>
 *
 * <p><b>Current Responsibility:</b> Validates the attempted email and allowed outcome values
 * ({@code SUCCESS}, {@code FAILURE}, {@code BLOCKED}), normalizes email casing, and persists a
 * {@link LoginAuditLog}. Uses {@code Propagation.REQUIRES_NEW} so the audit row commits in its own
 * transaction even if the caller's transaction rolls back due to an auth exception (e.g., wrong
 * password or locked account)—ensuring failed/blocked attempts are never lost.</p>
 *
 * <p><b>Next Flow:</b> Delegates to {@code LoginAuditRepository.save(...)} to insert into
 * {@code LOGIN_AUDIT_LOGS}, then returns control to {@code AuthService}.</p>
 */
@Service
public class LoginAuditService {

    private final LoginAuditRepository loginAuditRepository;

    public LoginAuditService(LoginAuditRepository loginAuditRepository) {
        this.loginAuditRepository = loginAuditRepository;
    }

    /**
     * Persists a single login audit event in a brand-new transaction ({@code REQUIRES_NEW}).
     *
     * @param email         attempted email or identifier (normalized to lowercase)
     * @param customerId    matched customer ID, or {@code null} if unknown
     * @param outcome       must be {@code SUCCESS}, {@code FAILURE}, or {@code BLOCKED}
     * @param failureReason short reason code (e.g., {@code INVALID_CREDENTIALS}, {@code ACCOUNT_LOCKED})
     * @param ipAddress     caller IP address from {@code HttpServletRequest}
     * @param userAgent     caller {@code User-Agent} header
     * @param correlationId request trace ID read from SLF4J MDC (set by {@code CorrelationIdFilter})
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordLoginAttempt(
            String email,
            Long customerId,
            String outcome,
            String failureReason,
            String ipAddress,
            String userAgent,
            String correlationId)  {

        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email must not be blank");
        }

        if (!"SUCCESS".equals(outcome)
                && !"FAILURE".equals(outcome)
                && !"BLOCKED".equals(outcome)) {
            throw new IllegalArgumentException("Invalid audit outcome");
        }

        LoginAuditLog log = new LoginAuditLog();

        log.setAttemptedEmail(
                email.trim().toLowerCase(Locale.ROOT));
        log.setEventType("LOGIN");
        log.setOutcome(outcome);
        log.setFailureReason(failureReason);
        log.setIpAddress(ipAddress);
        log.setUserAgent(userAgent);
        log.setCorrelationId(correlationId);
        log.setCustomerId(customerId);

        loginAuditRepository.save(log);
    }
}
