package com.fincore.notification;

/**
 * Strategy pattern interface representing a pluggable outbound notification delivery provider.
 *
 * <p><b>Previous Flow:</b> Implemented by {@link SmtpEmailProvider}, {@link TwilioSmsProvider},
 * and {@link SandboxNotificationProvider}, and invoked by {@link NotificationService}.
 *
 * <p><b>Current Responsibility:</b> Defines a uniform contract ({@code getChannel},
 * {@code getProviderName}, {@code isConfigured}, and {@code send}) so new email/SMS gateways can
 * be added without rewriting orchestration or persistence logic in {@link NotificationService}.
 *
 * <p><b>Next Flow:</b> Implementations deliver via SMTP, Twilio REST API, or the local sandbox
 * DB table and return a normalized {@link DeliveryResult}.
 */
public interface NotificationProvider {

    String getChannel();

    String getProviderName();

    boolean isConfigured();

    DeliveryResult send(Long customerId, String recipient, String subject, String plainBody, String htmlBody);
}
