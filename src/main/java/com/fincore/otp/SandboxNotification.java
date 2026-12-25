package com.fincore.otp;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * JPA entity mapped to the {@code SANDBOX_NOTIFICATIONS} table for simulated local message delivery.
 *
 * <p><b>Previous Flow:</b> Created and saved by {@code SandboxNotificationProvider#sendWithChannel}
 * (and by {@link OtpService} when {@code NotificationService} is absent in tests).
 *
 * <p><b>Current Responsibility:</b> Captures email/SMS notifications (including OTP text when
 * running in {@code SANDBOX} mode) inside the database so developers and learners can test full
 * OTP and alert workflows without paying for SMTP or Twilio credentials.
 *
 * <p><b>Next Flow:</b> Stored in {@code SANDBOX_NOTIFICATIONS} via
 * {@link SandboxNotificationRepository} and read back by {@link OtpService#getSandboxInbox}.
 */
@Entity
@Table(name = "SANDBOX_NOTIFICATIONS")
public class SandboxNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "NOTIFICATION_ID")
    private Long notificationId;

    @Column(name = "CUSTOMER_ID", nullable = false)
    private Long customerId;

    @Column(name = "CHANNEL", nullable = false, length = 20)
    private String channel;

    @Column(name = "RECIPIENT", nullable = false, length = 150)
    private String recipient;

    @Column(name = "SUBJECT", nullable = false, length = 150)
    private String subject;

    @Column(name = "BODY", nullable = false, length = 500)
    private String body;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    protected SandboxNotification() {
    }

    public SandboxNotification(
            Long customerId,
            String channel,
            String recipient,
            String subject,
            String body) {
        this.customerId = customerId;
        this.channel = channel;
        this.recipient = recipient;
        this.subject = subject;
        this.body = body;
    }

    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getNotificationId() {
        return notificationId;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public String getChannel() {
        return channel;
    }

    public String getRecipient() {
        return recipient;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
