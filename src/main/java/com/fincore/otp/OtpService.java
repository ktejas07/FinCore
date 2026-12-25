package com.fincore.otp;

import com.fincore.customer.Customer;
import com.fincore.customer.CustomerRepository;
import com.fincore.notification.NotificationService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Core service managing the full One-Time Password (OTP) lifecycle and security alert dispatch.
 *
 * <p><b>Previous Flow:</b> Called by {@link OtpController} (KYC, beneficiary, unfreeze, sandbox
 * inbox), {@code AuthService} (login OTP, registration verification, password reset, security
 * alerts, pre-login sandbox inbox), {@code AccountServiceImpl} (consuming KYC OTP, unfreeze OTP,
 * account alerts), {@code BeneficiaryServiceImpl} (beneficiary OTP), and {@code CustomerService}
 * (registration, email/mobile change OTPs, profile alerts).
 *
 * <p><b>Current Responsibility:</b> Enforces secure OTP rules and delegates delivery:
 * <ul>
 *   <li>Generates cryptographically strong 6-digit codes via {@link SecureRandom}.</li>
 *   <li>Hashes OTPs with BCrypt ({@link PasswordEncoder}) so plaintext codes are never stored in DB.</li>
 *   <li>Enforces a 30-second resend cooldown, a 5-OTPs/hour/purpose cap, 5-minute expiry, and
 *       3 maximum verification attempts to block brute-force and spam abuse.</li>
 *   <li>Separates {@code verifyOtp} from {@code consumeVerifiedOtp} (two-step KYC flow) while
 *       also offering single-step {@code verifyAndConsumeOtp} helpers for atomic flows.</li>
 *   <li>Provides static {@link #maskEmail} and {@link #maskPhone} helpers to avoid logging PII.</li>
 * </ul>
 *
 * <p><b>Next Flow:</b> Reads/writes {@code OTP_VERIFICATIONS} via {@link OtpVerificationRepository},
 * reads {@code CUSTOMERS} via {@link CustomerRepository}, and dispatches OTPs/alerts asynchronously
 * through {@code NotificationService} (falling back to {@link SandboxNotificationRepository} when
 * {@code notificationService} is {@code null}, e.g., in isolated unit tests).
 */
@Service
public class OtpService {

    // Purpose constants scope cooldowns, hourly caps, and verification lookups per workflow
    // so an OTP issued for one action (e.g., login) cannot be reused for another (e.g., unfreeze).
    public static final String PURPOSE_ACCOUNT_KYC = "ACCOUNT_KYC";
    public static final String PURPOSE_REGISTER_EMAIL = "REGISTER_EMAIL_VERIFY";
    public static final String PURPOSE_PASSWORD_RESET = "PASSWORD_RESET";
    public static final String PURPOSE_BENEFICIARY_ADD = "BENEFICIARY_ADD";
    public static final String PURPOSE_ACCOUNT_UNFREEZE = "ACCOUNT_UNFREEZE";
    public static final String PURPOSE_LOGIN_OTP = "LOGIN_OTP";
    public static final String PURPOSE_PROFILE_EMAIL_CHANGE = "PROFILE_EMAIL_CHANGE";
    public static final String PURPOSE_PROFILE_MOBILE_CHANGE = "PROFILE_MOBILE_CHANGE";

    private static final long EXPIRY_SECONDS = 300;
    private static final long RESEND_COOLDOWN_SECONDS = 30;
    private static final long MAX_OTPS_PER_HOUR = 5;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final OtpVerificationRepository otpRepository;
    private final SandboxNotificationRepository notificationRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notificationService;

    public OtpService(
            OtpVerificationRepository otpRepository,
            SandboxNotificationRepository notificationRepository,
            CustomerRepository customerRepository,
            PasswordEncoder passwordEncoder,
            NotificationService notificationService) {
        this.otpRepository = otpRepository;
        this.notificationRepository = notificationRepository;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
        this.notificationService = notificationService;
    }

    @Transactional
    public OtpSendResponse sendKycOtp(Long customerId) {
        return sendOtp(customerId, PURPOSE_ACCOUNT_KYC,
                "FinCore KYC Verification OTP",
                "Your FinCore account opening KYC OTP is %s. Valid for 5 minutes.");
    }

    @Transactional
    public OtpSendResponse sendRegistrationVerificationOtp(Long customerId) {
        return sendOtp(customerId, PURPOSE_REGISTER_EMAIL,
                "Verify Your FinCore Account",
                "Your FinCore registration verification OTP is %s. Valid for 5 minutes.");
    }

    @Transactional
    public OtpSendResponse sendPasswordResetOtp(Long customerId) {
        return sendOtp(customerId, PURPOSE_PASSWORD_RESET,
                "FinCore Password Reset OTP",
                "Your FinCore password reset OTP is %s. Valid for 5 minutes. If you did not request this, secure your account.");
    }

    @Transactional
    public OtpSendResponse sendBeneficiaryOtp(Long customerId) {
        return sendOtp(customerId, PURPOSE_BENEFICIARY_ADD,
                "FinCore Beneficiary Confirmation OTP",
                "Your FinCore OTP to activate a new beneficiary is %s. Valid for 5 minutes.");
    }

    @Transactional
    public OtpSendResponse sendUnfreezeOtp(Long customerId) {
        return sendOtp(customerId, PURPOSE_ACCOUNT_UNFREEZE,
                "FinCore Account Unfreeze OTP",
                "Your FinCore OTP to unfreeze your bank account is %s. Valid for 5 minutes.");
    }

    @Transactional
    public OtpSendResponse sendLoginOtp(Long customerId) {
        return sendOtp(customerId, PURPOSE_LOGIN_OTP,
                "FinCore Sign-In OTP",
                "Your FinCore one-time sign-in OTP is %s. Valid for 5 minutes. Never share this code.");
    }

    @Transactional
    public OtpSendResponse sendEmailChangeOtp(Long customerId, String newEmail) {
        return sendOtpToDestination(customerId, PURPOSE_PROFILE_EMAIL_CHANGE, newEmail, null,
                "Verify Your New FinCore Email",
                "Your FinCore OTP to confirm updating your email address is %s. Valid for 5 minutes.");
    }

    @Transactional
    public OtpSendResponse sendMobileChangeOtp(Long customerId, String newMobile) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new OtpException("Customer not found"));
        return sendOtpToDestination(customerId, PURPOSE_PROFILE_MOBILE_CHANGE, customer.getEmail(), newMobile,
                "Verify Your New FinCore Mobile Number",
                "Your FinCore OTP to confirm updating your mobile number is %s. Valid for 5 minutes.");
    }

    @Transactional
    public OtpSendResponse sendOtp(Long customerId, String purpose, String subject, String bodyTemplate) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new OtpException("Customer not found"));
        return sendOtpToDestination(customerId, purpose, customer.getEmail(), customer.getMobileNumber(), subject, bodyTemplate);
    }

    /**
     * Generates, hashes, stores, and dispatches a 6-digit OTP to explicit email/SMS destinations.
     * Supports profile email/mobile updates where the new unverified contact must receive the code.
     */
    @Transactional
    public OtpSendResponse sendOtpToDestination(
            Long customerId,
            String purpose,
            String emailDestination,
            String smsDestination,
            String subject,
            String bodyTemplate) {

        LocalDateTime now = LocalDateTime.now();

        // 1. Per-customer 30-second cooldown
        otpRepository.findTopByCustomerIdAndPurposeOrderByCreatedAtDesc(customerId, purpose)
                .ifPresent(latest -> {
                    long elapsed = Duration.between(latest.getCreatedAt(), now).getSeconds();
                    if (elapsed < RESEND_COOLDOWN_SECONDS) {
                        long waitSeconds = RESEND_COOLDOWN_SECONDS - elapsed;
                        throw new OtpRateLimitException(
                                "Please wait " + waitSeconds + " seconds before requesting another OTP",
                                waitSeconds
                        );
                    }
                });

        // 2. Per-customer hourly cap (max 5 OTPs/hour/purpose)
        long sentLastHour = otpRepository.countByCustomerIdAndPurposeAndCreatedAtAfter(
                customerId, purpose, now.minusHours(1));
        if (sentLastHour >= MAX_OTPS_PER_HOUR) {
            throw new OtpRateLimitException(
                    "Hourly OTP limit reached (" + MAX_OTPS_PER_HOUR + " per hour). Please try again later.",
                    3600
            );
        }

        // Cryptographically secure 6-digit code (zero-padded so values like 42 become "000042").
        String rawOtp = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        String storedDestination = PURPOSE_PROFILE_MOBILE_CHANGE.equals(purpose)
                ? smsDestination
                : emailDestination;

        // Store only the BCrypt hash in OTP_VERIFICATIONS so a DB leak never exposes active OTPs.
        OtpVerification otp = new OtpVerification();
        otp.setCustomerId(customerId);
        otp.setPurpose(purpose);
        otp.setOtpHash(passwordEncoder.encode(rawOtp));
        otp.setDestination(storedDestination);
        otp.setExpiresAt(now.plusSeconds(EXPIRY_SECONDS));

        OtpVerification saved = otpRepository.save(otp);

        // Pass raw code only to outbound delivery; store a masked summary in the notification history table.
        String deliveryBody = String.format(bodyTemplate, rawOtp);
        String maskedHistoryMsg = "One-time verification code sent for " + purpose + " (valid for 5 minutes).";

        if (notificationService != null) {
            notificationService.dispatchOtpAsync(
                    customerId,
                    emailDestination,
                    smsDestination,
                    subject,
                    deliveryBody,
                    maskedHistoryMsg
            );
        } else {
            // Fallback for unit tests or contexts wired without NotificationService.
            notificationRepository.save(new SandboxNotification(
                    customerId, "EMAIL", storedDestination, subject, deliveryBody));
        }

        String masked = PURPOSE_PROFILE_MOBILE_CHANGE.equals(purpose)
                ? maskPhone(smsDestination)
                : maskEmail(emailDestination);

        return new OtpSendResponse(
                saved.getOtpId(),
                masked,
                EXPIRY_SECONDS,
                "OTP sent to " + masked
        );
    }

    @Transactional
    public OtpVerifyResponse verifyKycOtp(Long customerId, OtpVerifyRequest request) {
        return verifyOtp(customerId, PURPOSE_ACCOUNT_KYC, request);
    }

    /**
     * Checks ownership, purpose, reuse, expiry, attempt limit (max 3), and BCrypt hash match.
     * Increments {@code attempts} on a wrong code and sets {@code verifiedAt} on success.
     */
    @Transactional
    public OtpVerifyResponse verifyOtp(Long customerId, String purpose, OtpVerifyRequest request) {
        OtpVerification otp = otpRepository
                .findByOtpIdAndCustomerIdAndPurpose(request.otpId(), customerId, purpose)
                .orElseThrow(() -> new OtpException("OTP request not found"));

        if (otp.getUsedAt() != null) {
            throw new OtpException("This OTP has already been used");
        }
        if (otp.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new OtpException("OTP has expired. Please request a new one");
        }
        if (otp.getAttempts() >= otp.getMaxAttempts()) {
            throw new OtpException("Maximum OTP attempts exceeded. Please request a new OTP");
        }

        // BCrypt constant-time comparison prevents plaintext handling and timing attacks.
        if (!passwordEncoder.matches(request.otpCode().trim(), otp.getOtpHash())) {
            otp.setAttempts(otp.getAttempts() + 1);
            otpRepository.save(otp);
            int remaining = otp.getMaxAttempts() - otp.getAttempts();
            throw new OtpException("Invalid OTP code. Remaining attempts: " + remaining);
        }

        otp.setVerifiedAt(LocalDateTime.now());
        otpRepository.save(otp);

        return new OtpVerifyResponse(otp.getOtpId(), true, "OTP verified successfully");
    }

    /**
     * Verifies and immediately consumes an OTP in one transaction, returning the destination
     * stored when the OTP was issued (used by profile email/mobile updates so the client cannot
     * swap in a different email/phone during step 2).
     */
    @Transactional
    public String verifyAndConsumeOtpReturnDestination(
            Long customerId, String purpose, Long otpId, String otpCode) {
        OtpVerification otp = otpRepository
                .findByOtpIdAndCustomerIdAndPurpose(otpId, customerId, purpose)
                .orElseThrow(() -> new OtpException("OTP request not found"));

        verifyOtp(customerId, purpose, new OtpVerifyRequest(otpId, otpCode));
        consumeVerifiedOtp(customerId, purpose, otpId);
        return otp.getDestination();
    }

    /**
     * Verifies and marks an OTP as used in one call for single-step flows (login, reset,
     * beneficiary activation, account unfreeze, registration verification).
     */
    @Transactional
    public void verifyAndConsumeOtp(Long customerId, String purpose, Long otpId, String otpCode) {
        verifyOtp(customerId, purpose, new OtpVerifyRequest(otpId, otpCode));
        consumeVerifiedOtp(customerId, purpose, otpId);
    }

    @Transactional
    public void consumeVerifiedKycOtp(Long customerId, Long otpId) {
        consumeVerifiedOtp(customerId, PURPOSE_ACCOUNT_KYC, otpId);
    }

    /**
     * Finalizes a previously verified OTP by stamping {@code usedAt} so it cannot be replayed.
     */
    @Transactional
    public void consumeVerifiedOtp(Long customerId, String purpose, Long otpId) {
        OtpVerification otp = otpRepository
                .findByOtpIdAndCustomerIdAndPurpose(otpId, customerId, purpose)
                .orElseThrow(() -> new OtpException("Valid OTP verification is required"));

        if (otp.getVerifiedAt() == null) {
            throw new OtpException("OTP has not been verified yet");
        }
        if (otp.getUsedAt() != null) {
            throw new OtpException("OTP has already been used");
        }
        if (otp.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new OtpException("OTP verification expired. Please verify again");
        }

        otp.setUsedAt(LocalDateTime.now());
        otpRepository.save(otp);
    }

    /**
     * Classifies an alert as {@code ACCOUNT_ALERT} or {@code SECURITY_ALERT} and dispatches it
     * asynchronously using the customer's notification preferences.
     */
    @Transactional
    public void recordSecurityAlert(Long customerId, String recipient, String subject, String body) {
        Customer customer = customerRepository.findById(customerId).orElse(null);
        String eventType = (subject != null && subject.toLowerCase().contains("account"))
                ? NotificationService.EVENT_ACCOUNT_ALERT
                : NotificationService.EVENT_SECURITY_ALERT;

        if (notificationService != null) {
            notificationService.dispatchAlertAsync(
                    customerId,
                    recipient,
                    customer != null ? customer.getMobileNumber() : null,
                    eventType,
                    subject,
                    body
            );
        } else {
            notificationRepository.save(new SandboxNotification(
                    customerId, "EMAIL", recipient, subject, body));
        }
    }

    // Returns the 10 most recent sandbox messages (newest first) for in-app testing/demos.
    @Transactional(readOnly = true)
    public List<SandboxNotificationResponse> getSandboxInbox(Long customerId) {
        return notificationRepository.findTop10ByCustomerIdOrderByCreatedAtDesc(customerId)
                .stream()
                .map(n -> new SandboxNotificationResponse(
                        n.getNotificationId(),
                        n.getChannel(),
                        n.getRecipient(),
                        n.getSubject(),
                        n.getBody(),
                        n.getCreatedAt()
                ))
                .toList();
    }

    // Masks local part of an email (e.g., "alice@mail.com" -> "a***@mail.com") for safe logs/UI.
    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) return "***";
        int at = email.indexOf('@');
        if (at <= 1) return "***" + (at >= 0 ? email.substring(at) : "");
        return email.charAt(0) + "***" + email.substring(at);
    }

    // Shows only the last 4 digits of a phone number for safe logs/UI.
    public static String maskPhone(String phone) {
        if (phone == null || phone.length() < 4) return "****";
        return "XXXXXX" + phone.substring(phone.length() - 4);
    }
}
