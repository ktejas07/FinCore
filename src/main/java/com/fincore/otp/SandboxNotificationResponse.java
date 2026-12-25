package com.fincore.otp;

import java.time.LocalDateTime;

/**
 * Immutable DTO representing a single message in the in-app sandbox inbox.
 *
 * <p><b>Previous Flow:</b> Mapped from {@link SandboxNotification} entities inside
 * {@link OtpService#getSandboxInbox}, which is called by {@link OtpController#getSandboxInbox}
 * and {@code AuthService#getSandboxInboxByEmail} (via {@code AuthController#getPreLoginSandboxInbox}).
 *
 * <p><b>Current Responsibility:</b> Exposes notification details safely as a Java {@code record}
 * without leaking internal JPA entity proxies or mutability to the web layer.
 *
 * <p><b>Next Flow:</b> Serialized to JSON and displayed in sandbox-inbox UI panels on the React
 * pages ({@code OpenAccountWizard}, {@code BeneficiariesPage}, {@code DashboardPage},
 * {@code ProfilePage}, {@code LoginPage}, {@code RegisterPage}, and {@code ForgotPasswordPage}).
 */
public record SandboxNotificationResponse(
        Long notificationId,
        String channel,
        String recipient,
        String subject,
        String body,
        LocalDateTime createdAt
) {}
