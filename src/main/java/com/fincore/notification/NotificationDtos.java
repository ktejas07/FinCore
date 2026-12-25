package com.fincore.notification;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Wrapper class grouping immutable request/response DTO records for the notification API.
 *
 * <p><b>Previous Flow:</b> Used by {@link NotificationController} (JSON binding/validation with
 * {@code @Valid}) and {@link NotificationService} (mapping entities and summary statistics).
 *
 * <p><b>Current Responsibility:</b> Keeps related notification API contracts in one cohesive
 * file using Java {@code record}s so internal JPA entities ({@link NotificationRecord},
 * {@link NotificationPreference}) and unmasked recipients are never exposed directly over HTTP.
 *
 * <p><b>Next Flow:</b> Serialized to/from JSON across {@code /api/notifications/**} endpoints and
 * consumed by {@code frontend/src/api/notificationApi.js}.
 */
public class NotificationDtos {

    // Single notification item returned to the UI with a masked recipient and delivery status.
    public record NotificationResponse(
            Long notificationId,
            String channel,
            String eventType,
            String provider,
            String maskedRecipient,
            String subject,
            String message,
            String status,
            boolean read,
            int retryCount,
            String providerMessageId,
            String errorMessage,
            LocalDateTime sentAt,
            LocalDateTime createdAt
    ) {}

    // Aggregated inbox response including counts, active provider flags, and latest notifications.
    public record NotificationSummaryResponse(
            long totalCount,
            long sentCount,
            long failedCount,
            long unreadCount,
            String activeEmailProvider,
            String activeSmsProvider,
            boolean emailLiveConfigured,
            boolean smsLiveConfigured,
            List<NotificationResponse> notifications
    ) {}

    // Current per-channel alert preference flags returned by GET/PUT /api/notifications/preferences.
    public record NotificationPreferencesResponse(
            boolean emailLoginAlerts,
            boolean smsLoginAlerts,
            boolean emailAcctAlerts,
            boolean smsAcctAlerts,
            boolean emailTxnAlerts,
            boolean smsTxnAlerts
    ) {}

    // Request body for updating Email/SMS alert preferences (OTP alerts always remain mandatory).
    public record UpdatePreferencesRequest(
            boolean emailLoginAlerts,
            boolean smsLoginAlerts,
            boolean emailAcctAlerts,
            boolean smsAcctAlerts,
            boolean emailTxnAlerts,
            boolean smsTxnAlerts
    ) {}

    // Request body for POST /api/notifications/test; restricts channel to EMAIL or SMS.
    public record TestNotificationRequest(
            @NotBlank(message = "Channel is required")
            @Pattern(regexp = "^(EMAIL|SMS)$", message = "Channel must be EMAIL or SMS")
            String channel
    ) {}
}
