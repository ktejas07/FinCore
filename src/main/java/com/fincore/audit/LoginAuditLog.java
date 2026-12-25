
package com.fincore.audit;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * JPA entity representing one row in the {@code LOGIN_AUDIT_LOGS} security audit table.
 *
 * <p><b>Previous Flow:</b> Instantiated and populated by {@code LoginAuditService.recordLoginAttempt(...)}
 * during password and OTP login attempts triggered through {@code AuthService}.</p>
 *
 * <p><b>Current Responsibility:</b> Stores an immutable-style security event record—attempted email,
 * linked {@code customerId} (nullable when the email does not match any user), {@code eventType}
 * ({@code LOGIN}), {@code outcome} ({@code SUCCESS}, {@code FAILURE}, or {@code BLOCKED}), failure
 * reason, client IP, User-Agent, and MDC {@code correlationId}—for troubleshooting and security
 * auditing. The no-arg constructor is {@code protected} because JPA needs it for reflection while
 * keeping casual direct construction limited.</p>
 *
 * <p><b>Next Flow:</b> Persisted by {@code LoginAuditRepository.save(...)} into the
 * {@code LOGIN_AUDIT_LOGS} database table.</p>
 */
@Entity
@Table(name = "LOGIN_AUDIT_LOGS")
public class LoginAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "AUDIT_ID")
    private Long auditId;

    @Column(name = "CUSTOMER_ID")
    private Long customerId;

    @Column(name = "ATTEMPTED_EMAIL", nullable = false, length = 150)
    private String attemptedEmail;

    @Column(name = "EVENT_TYPE", nullable = false, length = 30)
    private String eventType;

    @Column(name = "OUTCOME", nullable = false, length = 20)
    private String outcome;

    @Column(name = "FAILURE_REASON", length = 50)
    private String failureReason;

    @Column(name = "IP_ADDRESS", length = 45)
    private String ipAddress;

    @Column(name = "USER_AGENT", length = 500)
    private String userAgent;

    @Column(name = "CORRELATION_ID", length = 100)
    private String correlationId;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    protected LoginAuditLog() {
    }

    /** Auto-fills {@code createdAt} on first insert so callers cannot forget the event timestamp. */
    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getAuditId() {
        return auditId;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public String getAttemptedEmail() {
        return attemptedEmail;
    }

    public void setAttemptedEmail(String attemptedEmail) {
        this.attemptedEmail = attemptedEmail;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getOutcome() {
        return outcome;
    }

    public void setOutcome(String outcome) {
        this.outcome = outcome;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public void setFailureReason(String failureReason) {
        this.failureReason = failureReason;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public void setCorrelationId(String correlationId) {
        this.correlationId = correlationId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
