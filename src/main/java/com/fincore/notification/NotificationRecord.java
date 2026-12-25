package com.fincore.notification;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * JPA entity mapped to the {@code NOTIFICATIONS} table tracking every notification delivery record.
 *
 * <p><b>Previous Flow:</b> Created as {@code PENDING} and updated to {@code SENT}/{@code FAILED}
 * by {@link NotificationService#dispatchSingle}, and marked read by
 * {@link NotificationService#markRead}.
 *
 * <p><b>Current Responsibility:</b> Stores audit and UI inbox state: channel, event type, active
 * provider, recipient, safe {@code displayMessage} (never containing raw OTP codes), status,
 * read flag ({@code 1}/{@code 0}), retry counters, external provider message ID, and error info.
 *
 * <p><b>Next Flow:</b> Persisted and queried via {@link NotificationRecordRepository} against the
 * {@code NOTIFICATIONS} table.
 */
@Entity
@Table(name = "NOTIFICATIONS")
public class NotificationRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "NOTIFICATION_ID")
    private Long notificationId;

    @Column(name = "CUSTOMER_ID", nullable = false)
    private Long customerId;

    @Column(name = "CHANNEL", nullable = false, length = 20)
    private String channel;

    @Column(name = "EVENT_TYPE", nullable = false, length = 40)
    private String eventType;

    @Column(name = "PROVIDER", nullable = false, length = 20)
    private String provider;

    @Column(name = "RECIPIENT", nullable = false, length = 150)
    private String recipient;

    @Column(name = "SUBJECT", nullable = false, length = 150)
    private String subject;

    @Column(name = "DISPLAY_MESSAGE", nullable = false, length = 500)
    private String displayMessage;

    @Column(name = "STATUS", nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "IS_READ", nullable = false)
    private Integer read = 0;

    @Column(name = "RETRY_COUNT", nullable = false)
    private int retryCount = 0;

    @Column(name = "MAX_RETRIES", nullable = false)
    private int maxRetries = 3;

    @Column(name = "PROVIDER_MSG_ID", length = 100)
    private String providerMsgId;

    @Column(name = "ERROR_MESSAGE", length = 500)
    private String errorMessage;

    @Column(name = "SENT_AT")
    private LocalDateTime sentAt;

    @Column(name = "READ_AT")
    private LocalDateTime readAt;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    protected NotificationRecord() {
    }

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = LocalDateTime.now();
        if (status == null) status = "PENDING";
        if (read == null) read = 0;
    }

    public Long getNotificationId() { return notificationId; }
    public Long getCustomerId() { return customerId; }
    public void setCustomerId(Long customerId) { this.customerId = customerId; }
    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getRecipient() { return recipient; }
    public void setRecipient(String recipient) { this.recipient = recipient; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getDisplayMessage() { return displayMessage; }
    public void setDisplayMessage(String displayMessage) { this.displayMessage = displayMessage; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isRead() { return read != null && read == 1; }
    public void setRead(boolean isRead) { this.read = isRead ? 1 : 0; }
    public int getRetryCount() { return retryCount; }
    public void setRetryCount(int retryCount) { this.retryCount = retryCount; }
    public int getMaxRetries() { return maxRetries; }
    public void setMaxRetries(int maxRetries) { this.maxRetries = maxRetries; }
    public String getProviderMsgId() { return providerMsgId; }
    public void setProviderMsgId(String providerMsgId) { this.providerMsgId = providerMsgId; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime sentAt) { this.sentAt = sentAt; }
    public LocalDateTime getReadAt() { return readAt; }
    public void setReadAt(LocalDateTime readAt) { this.readAt = readAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
