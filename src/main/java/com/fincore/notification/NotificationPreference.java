package com.fincore.notification;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * JPA entity mapped to the {@code NOTIFICATION_PREFERENCES} table storing per-customer alert toggles.
 *
 * <p><b>Previous Flow:</b> Loaded, lazily created with defaults, and updated by
 * {@link NotificationService#getOrCreatePreferencesEntity} and
 * {@link NotificationService#updatePreferences}.
 *
 * <p><b>Current Responsibility:</b> Stores Email/SMS opt-in preferences as numeric {@code 1}/{@code 0}
 * columns (matching Oracle/SQL boolean conventions) while exposing clean {@code boolean} getters
 * and setters to Java code. Defaults enable all alerts except SMS login alerts.
 *
 * <p><b>Next Flow:</b> Persisted via {@link NotificationPreferenceRepository} in
 * {@code NOTIFICATION_PREFERENCES} and consulted by {@link NotificationService#isAllowed} before
 * sending non-mandatory alerts.
 */
@Entity
@Table(name = "NOTIFICATION_PREFERENCES")
public class NotificationPreference {

    @Id
    @Column(name = "CUSTOMER_ID")
    private Long customerId;

    @Column(name = "EMAIL_LOGIN_ALERTS", nullable = false)
    private Integer emailLoginAlerts = 1;

    @Column(name = "SMS_LOGIN_ALERTS", nullable = false)
    private Integer smsLoginAlerts = 0;

    @Column(name = "EMAIL_ACCT_ALERTS", nullable = false)
    private Integer emailAcctAlerts = 1;

    @Column(name = "SMS_ACCT_ALERTS", nullable = false)
    private Integer smsAcctAlerts = 1;

    @Column(name = "EMAIL_TXN_ALERTS", nullable = false)
    private Integer emailTxnAlerts = 1;

    @Column(name = "SMS_TXN_ALERTS", nullable = false)
    private Integer smsTxnAlerts = 1;

    @Column(name = "UPDATED_AT", nullable = false)
    private LocalDateTime updatedAt;

    protected NotificationPreference() {
    }

    public NotificationPreference(Long customerId) {
        this.customerId = customerId;
    }

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = LocalDateTime.now();
    }

    public Long getCustomerId() { return customerId; }
    public boolean isEmailLoginAlerts() { return emailLoginAlerts == 1; }
    public void setEmailLoginAlerts(boolean v) { this.emailLoginAlerts = v ? 1 : 0; }
    public boolean isSmsLoginAlerts() { return smsLoginAlerts == 1; }
    public void setSmsLoginAlerts(boolean v) { this.smsLoginAlerts = v ? 1 : 0; }
    public boolean isEmailAcctAlerts() { return emailAcctAlerts == 1; }
    public void setEmailAcctAlerts(boolean v) { this.emailAcctAlerts = v ? 1 : 0; }
    public boolean isSmsAcctAlerts() { return smsAcctAlerts == 1; }
    public void setSmsAcctAlerts(boolean v) { this.smsAcctAlerts = v ? 1 : 0; }
    public boolean isEmailTxnAlerts() { return emailTxnAlerts == 1; }
    public void setEmailTxnAlerts(boolean v) { this.emailTxnAlerts = v ? 1 : 0; }
    public boolean isSmsTxnAlerts() { return smsTxnAlerts == 1; }
    public void setSmsTxnAlerts(boolean v) { this.smsTxnAlerts = v ? 1 : 0; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
