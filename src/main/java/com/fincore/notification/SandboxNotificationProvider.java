package com.fincore.notification;

import com.fincore.otp.SandboxNotification;
import com.fincore.otp.SandboxNotificationRepository;
import org.springframework.stereotype.Component;

/**
 * Sandbox implementation of {@link NotificationProvider} for local development and demos.
 *
 * <p><b>Previous Flow:</b> Selected and invoked by {@link NotificationService#executeDelivery}
 * whenever live SMTP/Twilio mode is disabled or credentials are not configured.
 *
 * <p><b>Current Responsibility:</b> Implements {@link NotificationProvider} to simulate instant
 * delivery without external network calls or API keys. Uses {@link #sendWithChannel} so both
 * EMAIL and SMS test messages are saved cleanly into the local sandbox inbox.
 *
 * <p><b>Next Flow:</b> Persists a {@link SandboxNotification} via
 * {@link SandboxNotificationRepository} and returns {@code DeliveryResult.ok("SANDBOX", "sbx-<id>")}.
 */
@Component
public class SandboxNotificationProvider implements NotificationProvider {

    private final SandboxNotificationRepository sandboxRepository;

    public SandboxNotificationProvider(SandboxNotificationRepository sandboxRepository) {
        this.sandboxRepository = sandboxRepository;
    }

    @Override
    public String getChannel() {
        return "ANY";
    }

    @Override
    public String getProviderName() {
        return "SANDBOX";
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    // Disabled because sandbox storage needs the explicit channel (EMAIL or SMS) to display correctly.
    @Override
    public DeliveryResult send(Long customerId, String recipient, String subject, String plainBody, String htmlBody) {
        throw new UnsupportedOperationException("Use sendWithChannel for sandbox notifications");
    }

    // Stores the simulated message in SANDBOX_NOTIFICATIONS so it appears in the UI sandbox inbox.
    public DeliveryResult sendWithChannel(Long customerId, String channel, String recipient, String subject, String body) {
        SandboxNotification saved = sandboxRepository.save(
                new SandboxNotification(customerId, channel, recipient, subject, body)
        );
        return DeliveryResult.ok("SANDBOX", "sbx-" + saved.getNotificationId());
    }
}
