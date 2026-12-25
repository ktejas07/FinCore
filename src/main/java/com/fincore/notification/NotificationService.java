package com.fincore.notification;

import com.fincore.customer.Customer;
import com.fincore.customer.CustomerRepository;
import com.fincore.notification.NotificationDtos.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Orchestrates notification dispatch, provider selection, user preferences, and inbox management.
 *
 * <p><b>Previous Flow:</b> Called asynchronously by {@code OtpService}
 * ({@link #dispatchOtpAsync} and {@link #dispatchAlertAsync}) and synchronously by
 * {@link NotificationController} (summary, unread count, mark read, preferences, and test sends).
 *
 * <p><b>Current Responsibility:</b>
 * <ul>
 *   <li>Runs background sends via {@code @Async("notificationExecutor")} (configured in
 *       {@code AsyncConfig}) so slow SMTP/Twilio calls never block user-facing HTTP responses.</li>
 *   <li>Selects {@code SMTP}, {@code TWILIO}, or {@code SANDBOX} based on config properties
 *       ({@code fincore.notification.email.provider}, {@code fincore.notification.sms.provider})
 *       and whether credentials are actually present, safely falling back to {@code SANDBOX}.</li>
 *   <li>Persists a {@code PENDING} {@link NotificationRecord} before delivery, then updates it to
 *       {@code SENT} or {@code FAILED} (incrementing {@code retryCount} on failure).</li>
 *   <li>Enforces customer preferences for non-mandatory alerts while always sending {@code OTP}
 *       and {@code TEST} messages.</li>
 * </ul>
 *
 * <p><b>Next Flow:</b> Reads/writes {@code NOTIFICATIONS} and {@code NOTIFICATION_PREFERENCES}
 * via repositories, builds HTML with {@link EmailTemplateBuilder}, and delegates actual delivery
 * to {@link SmtpEmailProvider}, {@link TwilioSmsProvider}, or {@link SandboxNotificationProvider}.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    public static final String CHANNEL_EMAIL = "EMAIL";
    public static final String CHANNEL_SMS = "SMS";
    public static final String EVENT_OTP = "OTP";
    public static final String EVENT_SECURITY_ALERT = "SECURITY_ALERT";
    public static final String EVENT_ACCOUNT_ALERT = "ACCOUNT_ALERT";
    public static final String EVENT_TXN_ALERT = "TXN_ALERT";
    public static final String EVENT_TEST = "TEST";

    private final NotificationRecordRepository recordRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final CustomerRepository customerRepository;
    private final SmtpEmailProvider smtpEmailProvider;
    private final TwilioSmsProvider twilioSmsProvider;
    private final SandboxNotificationProvider sandboxProvider;
    private final EmailTemplateBuilder emailTemplateBuilder;
    private final String emailProviderMode;
    private final String smsProviderMode;

    public NotificationService(
            NotificationRecordRepository recordRepository,
            NotificationPreferenceRepository preferenceRepository,
            CustomerRepository customerRepository,
            SmtpEmailProvider smtpEmailProvider,
            TwilioSmsProvider twilioSmsProvider,
            SandboxNotificationProvider sandboxProvider,
            EmailTemplateBuilder emailTemplateBuilder,
            @Value("${fincore.notification.email.provider:SANDBOX}") String emailProviderMode,
            @Value("${fincore.notification.sms.provider:SANDBOX}") String smsProviderMode) {
        this.recordRepository = recordRepository;
        this.preferenceRepository = preferenceRepository;
        this.customerRepository = customerRepository;
        this.smtpEmailProvider = smtpEmailProvider;
        this.twilioSmsProvider = twilioSmsProvider;
        this.sandboxProvider = sandboxProvider;
        this.emailTemplateBuilder = emailTemplateBuilder;
        this.emailProviderMode = emailProviderMode.trim().toUpperCase();
        this.smsProviderMode = smsProviderMode.trim().toUpperCase();
    }

    /**
     * Dispatches OTP over both Email and SMS (mandatory security channel — ignores opt-out).
     * Never persists the raw OTP inside NOTIFICATIONS.DISPLAY_MESSAGE.
     */
    @Async("notificationExecutor")
    public void dispatchOtpAsync(
            Long customerId,
            String email,
            String mobileNumber,
            String subject,
            String rawBody,
            String maskedDisplayMessage) {

        dispatchSingle(customerId, CHANNEL_EMAIL, EVENT_OTP, email, subject, rawBody, maskedDisplayMessage);

        if (mobileNumber != null && !mobileNumber.isBlank()) {
            dispatchSingle(customerId, CHANNEL_SMS, EVENT_OTP, mobileNumber, subject, rawBody, maskedDisplayMessage);
        }
    }

    /**
     * Dispatches an alert respecting customer Email/SMS preferences.
     */
    @Async("notificationExecutor")
    public void dispatchAlertAsync(
            Long customerId,
            String email,
            String mobileNumber,
            String eventType,
            String subject,
            String messageBody) {

        NotificationPreference prefs = getOrCreatePreferencesEntity(customerId);

        if (email != null && !email.isBlank() && isAllowed(prefs, CHANNEL_EMAIL, eventType)) {
            dispatchSingle(customerId, CHANNEL_EMAIL, eventType, email, subject, messageBody, messageBody);
        }
        if (mobileNumber != null && !mobileNumber.isBlank() && isAllowed(prefs, CHANNEL_SMS, eventType)) {
            dispatchSingle(customerId, CHANNEL_SMS, eventType, mobileNumber, subject, messageBody, messageBody);
        }
    }

    /**
     * Synchronously sends a test EMAIL or SMS to verify the customer's active notification setup.
     */
    @Transactional
    public NotificationResponse sendTestNotification(Long customerId, String channel) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new IllegalArgumentException("Customer not found"));

        String normalizedChannel = channel.trim().toUpperCase();
        String recipient = CHANNEL_EMAIL.equals(normalizedChannel)
                ? customer.getEmail()
                : customer.getMobileNumber();

        if (recipient == null || recipient.isBlank()) {
            throw new IllegalArgumentException("No " + normalizedChannel + " destination configured on your profile");
        }

        String subject = "FinCore Real-Time " + normalizedChannel + " Test";
        String body = "This is a live test alert from FinCore Digital Banking confirming your "
                + normalizedChannel + " notification channel is working.";

        NotificationRecord saved = dispatchSingle(
                customerId, normalizedChannel, EVENT_TEST, recipient, subject, body, body);
        return toResponse(saved);
    }

    /**
     * Persists a PENDING record first (audit trail even if delivery fails or throws), invokes the
     * resolved provider, and updates the record with SENT/FAILED outcome details.
     */
    public NotificationRecord dispatchSingle(
            Long customerId,
            String channel,
            String eventType,
            String recipient,
            String subject,
            String deliveryBody,
            String safeDisplayMessage) {

        String providerName = resolveProviderName(channel);

        NotificationRecord record = new NotificationRecord();
        record.setCustomerId(customerId);
        record.setChannel(channel);
        record.setEventType(eventType);
        record.setProvider(providerName);
        record.setRecipient(recipient);
        record.setSubject(subject);
        record.setDisplayMessage(truncate(safeDisplayMessage, 500));
        record.setStatus("PENDING");
        record = recordRepository.save(record);

        DeliveryResult result = executeDelivery(customerId, channel, providerName, recipient, subject, deliveryBody, eventType);

        record.setProvider(result.provider());
        if (result.success()) {
            record.setStatus("SENT");
            record.setProviderMsgId(result.providerMessageId());
            record.setSentAt(LocalDateTime.now());
            record.setErrorMessage(null);
        } else {
            record.setStatus("FAILED");
            record.setRetryCount(record.getRetryCount() + 1);
            record.setErrorMessage(truncate(result.errorMessage(), 500));
        }

        return recordRepository.save(record);
    }

    // Routes delivery to SMTP (with escaped HTML email), Twilio SMS, or local Sandbox storage.
    private DeliveryResult executeDelivery(
            Long customerId,
            String channel,
            String providerName,
            String recipient,
            String subject,
            String deliveryBody,
            String eventType) {

        if ("SMTP".equals(providerName) && CHANNEL_EMAIL.equals(channel)) {
            String html = emailTemplateBuilder.buildHtml(subject, deliveryBody, eventType);
            return smtpEmailProvider.send(customerId, recipient, subject, deliveryBody, html);
        }
        if ("TWILIO".equals(providerName) && CHANNEL_SMS.equals(channel)) {
            return twilioSmsProvider.send(customerId, recipient, subject, deliveryBody, null);
        }
        log.debug("Using SANDBOX provider for channel={} eventType={} customerId={}", channel, eventType, customerId);
        return sandboxProvider.sendWithChannel(customerId, channel, recipient, subject, deliveryBody);
    }

    // Falls back to SANDBOX automatically when live mode is off or credentials are missing.
    private String resolveProviderName(String channel) {
        if (CHANNEL_EMAIL.equals(channel)) {
            return ("SMTP".equals(emailProviderMode) && smtpEmailProvider.isConfigured()) ? "SMTP" : "SANDBOX";
        }
        if (CHANNEL_SMS.equals(channel)) {
            return ("TWILIO".equals(smsProviderMode) && twilioSmsProvider.isConfigured()) ? "TWILIO" : "SANDBOX";
        }
        return "SANDBOX";
    }

    // Mandatory OTP and manual TEST messages always bypass user opt-out preferences.
    private boolean isAllowed(NotificationPreference prefs, String channel, String eventType) {
        if (EVENT_OTP.equals(eventType) || EVENT_TEST.equals(eventType)) {
            return true;
        }
        return switch (eventType) {
            case EVENT_SECURITY_ALERT -> CHANNEL_EMAIL.equals(channel)
                    ? prefs.isEmailLoginAlerts()
                    : prefs.isSmsLoginAlerts();
            case EVENT_ACCOUNT_ALERT -> CHANNEL_EMAIL.equals(channel)
                    ? prefs.isEmailAcctAlerts()
                    : prefs.isSmsAcctAlerts();
            case EVENT_TXN_ALERT -> CHANNEL_EMAIL.equals(channel)
                    ? prefs.isEmailTxnAlerts()
                    : prefs.isSmsTxnAlerts();
            default -> true;
        };
    }

    @Transactional(readOnly = true)
    public NotificationSummaryResponse getSummary(Long customerId, String channelFilter) {
        List<NotificationRecord> records = (channelFilter != null && !channelFilter.isBlank()
                && !"ALL".equalsIgnoreCase(channelFilter))
                ? recordRepository.findTop50ByCustomerIdAndChannelOrderByCreatedAtDesc(
                        customerId, channelFilter.trim().toUpperCase())
                : recordRepository.findTop50ByCustomerIdOrderByCreatedAtDesc(customerId);

        long sentCount = recordRepository.countByCustomerIdAndStatus(customerId, "SENT");
        long failedCount = recordRepository.countByCustomerIdAndStatus(customerId, "FAILED");
        long unreadCount = recordRepository.countByCustomerIdAndRead(customerId, 0);

        return new NotificationSummaryResponse(
                sentCount + failedCount,
                sentCount,
                failedCount,
                unreadCount,
                resolveProviderName(CHANNEL_EMAIL),
                resolveProviderName(CHANNEL_SMS),
                smtpEmailProvider.isConfigured(),
                twilioSmsProvider.isConfigured(),
                records.stream().map(this::toResponse).toList()
        );
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(Long customerId) {
        return recordRepository.countByCustomerIdAndRead(customerId, 0);
    }

    @Transactional
    public NotificationResponse markRead(Long customerId, Long notificationId) {
        NotificationRecord record = recordRepository
                .findByNotificationIdAndCustomerId(notificationId, customerId)
                .orElseThrow(() -> new IllegalArgumentException("Notification not found"));
        if (!record.isRead()) {
            record.setRead(true);
            record.setReadAt(LocalDateTime.now());
            record = recordRepository.save(record);
        }
        return toResponse(record);
    }

    @Transactional
    public int markAllRead(Long customerId) {
        return recordRepository.markAllRead(customerId, LocalDateTime.now());
    }

    @Transactional
    public NotificationPreferencesResponse getPreferences(Long customerId) {
        NotificationPreference p = getOrCreatePreferencesEntity(customerId);
        return new NotificationPreferencesResponse(
                p.isEmailLoginAlerts(),
                p.isSmsLoginAlerts(),
                p.isEmailAcctAlerts(),
                p.isSmsAcctAlerts(),
                p.isEmailTxnAlerts(),
                p.isSmsTxnAlerts()
        );
    }

    @Transactional
    public NotificationPreferencesResponse updatePreferences(Long customerId, UpdatePreferencesRequest req) {
        NotificationPreference p = getOrCreatePreferencesEntity(customerId);
        p.setEmailLoginAlerts(req.emailLoginAlerts());
        p.setSmsLoginAlerts(req.smsLoginAlerts());
        p.setEmailAcctAlerts(req.emailAcctAlerts());
        p.setSmsAcctAlerts(req.smsAcctAlerts());
        p.setEmailTxnAlerts(req.emailTxnAlerts());
        p.setSmsTxnAlerts(req.smsTxnAlerts());
        NotificationPreference saved = preferenceRepository.save(p);
        return new NotificationPreferencesResponse(
                saved.isEmailLoginAlerts(),
                saved.isSmsLoginAlerts(),
                saved.isEmailAcctAlerts(),
                saved.isSmsAcctAlerts(),
                saved.isEmailTxnAlerts(),
                saved.isSmsTxnAlerts()
        );
    }

    private NotificationPreference getOrCreatePreferencesEntity(Long customerId) {
        return preferenceRepository.findById(customerId)
                .orElseGet(() -> preferenceRepository.save(new NotificationPreference(customerId)));
    }

    private NotificationResponse toResponse(NotificationRecord n) {
        return new NotificationResponse(
                n.getNotificationId(),
                n.getChannel(),
                n.getEventType(),
                n.getProvider(),
                maskRecipient(n.getChannel(), n.getRecipient()),
                n.getSubject(),
                n.getDisplayMessage(),
                n.getStatus(),
                n.isRead(),
                n.getRetryCount(),
                n.getProviderMsgId(),
                n.getErrorMessage(),
                n.getSentAt(),
                n.getCreatedAt()
        );
    }

    // Masks email/phone before returning to the API response so full PII is not exposed in inbox lists.
    private String maskRecipient(String channel, String recipient) {
        if (recipient == null || recipient.isBlank()) return "***";
        if (CHANNEL_EMAIL.equals(channel)) {
            int at = recipient.indexOf('@');
            if (at <= 1) return "***" + (at >= 0 ? recipient.substring(at) : "");
            return recipient.charAt(0) + "***" + recipient.substring(at);
        }
        if (recipient.length() <= 4) return "****";
        return "X".repeat(Math.max(4, recipient.length() - 4)) + recipient.substring(recipient.length() - 4);
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
