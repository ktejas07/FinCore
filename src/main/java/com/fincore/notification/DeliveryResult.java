package com.fincore.notification;

/**
 * Immutable value object capturing the outcome of a single notification delivery attempt.
 *
 * <p><b>Previous Flow:</b> Created via static factory methods {@link #ok} or {@link #fail} inside
 * {@link NotificationProvider} implementations ({@link SmtpEmailProvider},
 * {@link TwilioSmsProvider}, and {@link SandboxNotificationProvider}).
 *
 * <p><b>Current Responsibility:</b> Standardizes provider responses using a Java {@code record}
 * so {@link NotificationService} handles SMTP, Twilio, and Sandbox outcomes uniformly without
 * provider-specific exception handling.
 *
 * <p><b>Next Flow:</b> Returned to {@link NotificationService#dispatchSingle}, which updates the
 * {@link NotificationRecord} status ({@code SENT}/{@code FAILED}), message ID, retry count, and
 * error details.
 */
public record DeliveryResult(
        boolean success,
        String provider,
        String providerMessageId,
        String errorMessage
) {
    public static DeliveryResult ok(String provider, String messageId) {
        return new DeliveryResult(true, provider, messageId, null);
    }

    public static DeliveryResult fail(String provider, String error) {
        return new DeliveryResult(false, provider, null, error);
    }
}
