package com.fincore.notification;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * SMTP email strategy implementing {@link NotificationProvider} via Spring's {@link JavaMailSender}.
 *
 * <p><b>Previous Flow:</b> Checked via {@link #isConfigured()} and invoked by
 * {@link NotificationService#executeDelivery} when email provider mode is {@code SMTP}.
 *
 * <p><b>Current Responsibility:</b> Uses {@link ObjectProvider}{@code <JavaMailSender>} so the app
 * still starts cleanly when mail auto-configuration is absent, checks non-blank SMTP credentials,
 * sends multipart UTF-8 emails (plain text + HTML), and converts failures into
 * {@link DeliveryResult#fail} instead of crashing the async worker.
 *
 * <p><b>Next Flow:</b> Connects to the configured SMTP server (e.g., {@code smtp.gmail.com:587}
 * with STARTTLS from {@code application.properties}) and returns a {@link DeliveryResult}.
 */
@Component
public class SmtpEmailProvider implements NotificationProvider {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailProvider.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String fromAddress;
    private final String username;
    private final String password;

    public SmtpEmailProvider(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${fincore.notification.email.from:no-reply@fincore.local}") String fromAddress,
            @Value("${spring.mail.username:}") String username,
            @Value("${spring.mail.password:}") String password) {
        this.mailSenderProvider = mailSenderProvider;
        this.fromAddress = fromAddress;
        this.username = username;
        this.password = password;
    }

    @Override
    public String getChannel() {
        return "EMAIL";
    }

    @Override
    public String getProviderName() {
        return "SMTP";
    }

    @Override
    public boolean isConfigured() {
        return mailSenderProvider.getIfAvailable() != null
                && !username.isBlank()
                && !password.isBlank();
    }

    // Sends a multipart email containing both plain-text fallback and styled HTML body.
    @Override
    public DeliveryResult send(Long customerId, String recipient, String subject, String plainBody, String htmlBody) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (!isConfigured() || sender == null) {
            return DeliveryResult.fail("SMTP",
                    "SMTP credentials missing. Set FINCORE_MAIL_USERNAME and FINCORE_MAIL_PASSWORD (Gmail App Password).");
        }

        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(username.isBlank() ? fromAddress : username);
            helper.setTo(recipient);
            helper.setSubject(subject);
            helper.setText(plainBody, htmlBody);

            sender.send(message);
            String msgId = "smtp-" + UUID.randomUUID().toString().substring(0, 12);
            log.info("SMTP email delivered for customerId={} msgId={}", customerId, msgId);
            return DeliveryResult.ok("SMTP", msgId);
        } catch (Exception ex) {
            log.warn("SMTP email delivery failed for customerId={}: {}", customerId, ex.getMessage());
            return DeliveryResult.fail("SMTP", truncate(ex.getMessage(), 450));
        }
    }

    private String truncate(String s, int max) {
        if (s == null) return "Unknown SMTP error";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
