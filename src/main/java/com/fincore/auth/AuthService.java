package com.fincore.auth;

import com.fincore.audit.LoginAuditService;
import com.fincore.customer.Customer;
import com.fincore.customer.CustomerRepository;
import com.fincore.otp.OtpException;
import com.fincore.otp.OtpSendResponse;
import com.fincore.otp.OtpService;
import com.fincore.otp.SandboxNotificationResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * Core authentication and credential-lifecycle service.
 *
 * <p><b>Previous Flow:</b> Called by {@code AuthController} for password login, OTP login, token
 * refresh customer checks, email verification, password reset/change, and sandbox inbox lookup
 * (also unit-tested in {@code AuthServiceTest}).</p>
 *
 * <p><b>Current Responsibility:</b> Coordinates security defenses around customer identity:
 * <ul>
 *   <li><b>Timing-attack defense:</b> pre-computes a dummy BCrypt hash at startup and runs
 *       {@code passwordEncoder.matches(...)} even when an email does not exist, keeping response
 *       times similar so attackers cannot enumerate registered emails.</li>
 *   <li><b>Account status &amp; lockout:</b> blocks unverified, inactive, or locked accounts and
 *       delegates attempt counting/unlocking to {@code LoginAttemptService} ({@code REQUIRES_NEW}).</li>
 *   <li><b>Enumeration-safe responses:</b> returns generic messages/exceptions so callers cannot
 *       tell whether an account exists, is unverified, or has the wrong password.</li>
 *   <li><b>Audit &amp; alerting:</b> logs every login attempt via {@code LoginAuditService} with the
 *       MDC {@code correlationId} (populated by {@code CorrelationIdFilter}) and records security alerts
 *       via {@code OtpService}.</li>
 *   <li><b>Session revocation:</b> calls {@code RefreshTokenService.revokeAllForCustomer(...)} after
 *       password resets and changes.</li>
 * </ul></p>
 *
 * <p><b>Next Flow:</b> Reads/writes {@code Customer} via {@code CustomerRepository}, calls
 * {@code LoginAttemptService}, {@code LoginAuditService}, {@code OtpService}, and
 * {@code RefreshTokenService}, and returns an authenticated {@code Customer} or DTO back to
 * {@code AuthController} (or throws {@link InvalidCredentialsException},
 * {@link InvalidTokenException}, or {@code OtpException} for {@code GlobalExceptionHandler}).</p>
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    /** SLF4J MDC key set by {@code CorrelationIdFilter} at the start of each HTTP request. */
    private static final String MDC_CORRELATION_ID = "correlationId";

    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final LoginAuditService loginAuditService;
    private final LoginAttemptService loginAttemptService;
    private final OtpService otpService;
    private final RefreshTokenService refreshTokenService;
    private final String dummyPasswordHash;

    public AuthService(
            CustomerRepository customerRepository,
            PasswordEncoder passwordEncoder,
            LoginAuditService loginAuditService,
            LoginAttemptService loginAttemptService,
            OtpService otpService,
            RefreshTokenService refreshTokenService) {

        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
        this.loginAuditService = loginAuditService;
        this.loginAttemptService = loginAttemptService;
        this.otpService = otpService;
        this.refreshTokenService = refreshTokenService;
        // Pre-hash a dummy secret once at startup (BCrypt cost 12 from SecurityConfig) for constant-work unknown-email checks.
        this.dummyPasswordHash = passwordEncoder.encode("FinCore-Timing-Defense-Dummy-99!");
    }

    /**
     * Authenticates a customer using email and password, enforcing email verification, ACTIVE status,
     * temporary account lockouts, BCrypt password verification, audit logging, and login alerts.
     */
    public Customer authenticate(
            String email,
            String rawPassword,
            String ipAddress,
            String userAgent) {

        String normalizedEmail = normalizeEmail(email);
        log.info("Login attempt received for {}", OtpService.maskEmail(normalizedEmail));

        Customer customer = customerRepository
                .findByEmailIgnoreCase(normalizedEmail)
                .orElse(null);

        if (customer == null) {
            // Equalize BCrypt response time to prevent timing-based email enumeration
            passwordEncoder.matches(rawPassword, dummyPasswordHash);
            audit(normalizedEmail, null, "FAILURE", "INVALID_CREDENTIALS", ipAddress, userAgent);
            throw new InvalidCredentialsException();
        }

        Long customerId = customer.getCustomerId();

        if ("PENDING_VERIFICATION".equalsIgnoreCase(customer.getAccountStatus()) || !customer.isEmailVerified()) {
            audit(normalizedEmail, customerId, "BLOCKED", "EMAIL_NOT_VERIFIED", ipAddress, userAgent);
            throw new InvalidCredentialsException();
        }

        if (!"ACTIVE".equalsIgnoreCase(customer.getAccountStatus())) {
            audit(normalizedEmail, customerId, "BLOCKED", "ACCOUNT_NOT_ACTIVE", ipAddress, userAgent);
            throw new InvalidCredentialsException();
        }

        LocalDateTime lockedUntil = customer.getLockedUntil();
        if (lockedUntil != null) {
            if (LocalDateTime.now().isBefore(lockedUntil)) {
                audit(normalizedEmail, customerId, "BLOCKED", "ACCOUNT_LOCKED", ipAddress, userAgent);
                throw new InvalidCredentialsException();
            }
            // Lock window has passed: clear it in a separate transaction before checking the password.
            loginAttemptService.clearExpiredLock(customerId);
            customer.setFailedLoginAttempts(0);
            customer.setLockedUntil(null);
        }

        if (!passwordEncoder.matches(rawPassword, customer.getPasswordHash())) {
            loginAttemptService.recordFailure(customerId);
            audit(normalizedEmail, customerId, "FAILURE", "INVALID_CREDENTIALS", ipAddress, userAgent);
            throw new InvalidCredentialsException();
        }

        loginAttemptService.resetAttempts(customerId);
        audit(normalizedEmail, customerId, "SUCCESS", null, ipAddress, userAgent);

        otpService.recordSecurityAlert(
                customerId,
                customer.getEmail(),
                "FinCore Login Alert",
                "Successful sign-in detected from IP " + (ipAddress != null ? ipAddress : "unknown") + "."
        );

        return customer;
    }

    /**
     * Sends a one-time sign-in OTP when an active, verified account matches the email or mobile
     * identifier; always returns the same generic message to avoid user enumeration.
     */
    @Transactional
    public OtpDispatchResponse sendLoginOtp(String rawIdentifier) {
        Customer customer = findByEmailOrMobile(rawIdentifier);
        Long otpId = null;

        if (customer != null
                && "ACTIVE".equalsIgnoreCase(customer.getAccountStatus())
                && customer.isEmailVerified()) {
            OtpSendResponse sent = otpService.sendLoginOtp(customer.getCustomerId());
            otpId = sent.otpId();
        }

        return new OtpDispatchResponse(
                otpId,
                "If an active account matches that email or mobile number, a sign-in OTP has been sent."
        );
    }

    /**
     * Authenticates a customer using email/mobile plus a 6-digit login OTP, enforcing ACTIVE status
     * and lockout checks, consuming the OTP so it cannot be replayed, and resetting failed attempts.
     */
    @Transactional
    public Customer authenticateWithOtp(
            String rawIdentifier,
            Long otpId,
            String otpCode,
            String ipAddress,
            String userAgent) {

        String identifier = rawIdentifier.trim();
        Customer customer = findByEmailOrMobile(identifier);

        if (customer == null) {
            audit(identifier.toLowerCase(Locale.ROOT), null, "FAILURE", "OTP_LOGIN_INVALID", ipAddress, userAgent);
            throw new InvalidCredentialsException();
        }

        Long customerId = customer.getCustomerId();
        if (!"ACTIVE".equalsIgnoreCase(customer.getAccountStatus()) || !customer.isEmailVerified()) {
            audit(customer.getEmail(), customerId, "BLOCKED", "ACCOUNT_NOT_ACTIVE", ipAddress, userAgent);
            throw new InvalidCredentialsException();
        }

        if (customer.getLockedUntil() != null && LocalDateTime.now().isBefore(customer.getLockedUntil())) {
            audit(customer.getEmail(), customerId, "BLOCKED", "ACCOUNT_LOCKED", ipAddress, userAgent);
            throw new InvalidCredentialsException();
        }

        otpService.verifyAndConsumeOtp(customerId, OtpService.PURPOSE_LOGIN_OTP, otpId, otpCode);
        loginAttemptService.resetAttempts(customerId);
        audit(customer.getEmail(), customerId, "SUCCESS", "OTP_LOGIN", ipAddress, userAgent);

        otpService.recordSecurityAlert(
                customerId,
                customer.getEmail(),
                "FinCore OTP Login Alert",
                "Successful OTP sign-in detected from IP " + (ipAddress != null ? ipAddress : "unknown") + "."
        );

        return customer;
    }

    /** Treats identifiers containing {@code @} as email (case-insensitive) and others as mobile numbers. */
    private Customer findByEmailOrMobile(String rawIdentifier) {
        String id = rawIdentifier.trim();
        if (id.contains("@")) {
            return customerRepository.findByEmailIgnoreCase(id.toLowerCase(Locale.ROOT)).orElse(null);
        }
        return customerRepository.findByMobileNumber(id).orElse(null);
    }

    /**
     * Loads a customer for refresh-token exchange or password change, rejecting missing, unverified,
     * or non-ACTIVE accounts with {@link InvalidTokenException} (HTTP 401).
     */
    @Transactional(readOnly = true)
    public Customer getActiveCustomer(Long customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new InvalidTokenException("Customer account not found"));

        if (!"ACTIVE".equalsIgnoreCase(customer.getAccountStatus()) || !customer.isEmailVerified()) {
            throw new InvalidTokenException("Customer account is not active");
        }
        return customer;
    }

    /**
     * Verifies and consumes the registration email OTP, marks the customer verified and {@code ACTIVE},
     * and records a welcome notification in the sandbox inbox.
     */
    @Transactional
    public void verifyRegistrationEmail(String email, Long otpId, String otpCode) {
        String normalizedEmail = normalizeEmail(email);
        Customer customer = customerRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new OtpException("Invalid verification request"));

        otpService.verifyAndConsumeOtp(customer.getCustomerId(), OtpService.PURPOSE_REGISTER_EMAIL, otpId, otpCode);
        customer.setEmailVerified(true);
        customer.setAccountStatus("ACTIVE");
        customerRepository.save(customer);

        otpService.recordSecurityAlert(
                customer.getCustomerId(),
                customer.getEmail(),
                "Welcome to FinCore",
                "Your email has been verified and your FinCore profile is now active."
        );
    }

    /** Resends a registration verification OTP only for unverified accounts with a generic response. */
    @Transactional
    public OtpDispatchResponse resendRegistrationVerification(String email) {
        String normalizedEmail = normalizeEmail(email);
        Long otpId = null;

        Customer customer = customerRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);
        if (customer != null && !customer.isEmailVerified()) {
            OtpSendResponse sent = otpService.sendRegistrationVerificationOtp(customer.getCustomerId());
            otpId = sent.otpId();
        }

        return new OtpDispatchResponse(
                otpId,
                "If an unverified account exists for this email, a verification OTP has been sent."
        );
    }

    /** Starts password reset by sending an OTP only for ACTIVE accounts with a generic response. */
    @Transactional
    public OtpDispatchResponse initiatePasswordReset(String email) {
        String normalizedEmail = normalizeEmail(email);
        Long otpId = null;

        Customer customer = customerRepository.findByEmailIgnoreCase(normalizedEmail).orElse(null);
        if (customer != null && "ACTIVE".equalsIgnoreCase(customer.getAccountStatus())) {
            OtpSendResponse sent = otpService.sendPasswordResetOtp(customer.getCustomerId());
            otpId = sent.otpId();
        }

        return new OtpDispatchResponse(
                otpId,
                "If an active account exists for this email, a password reset OTP has been sent."
        );
    }

    /**
     * Completes password reset after verifying the OTP: stores a new BCrypt hash, clears lockouts,
     * and revokes all existing refresh tokens so stolen sessions cannot survive the reset.
     */
    @Transactional
    public void resetPassword(String email, Long otpId, String otpCode, String newPassword) {
        String normalizedEmail = normalizeEmail(email);
        Customer customer = customerRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new OtpException("Invalid password reset request"));

        otpService.verifyAndConsumeOtp(customer.getCustomerId(), OtpService.PURPOSE_PASSWORD_RESET, otpId, otpCode);

        customer.setPasswordHash(passwordEncoder.encode(newPassword));
        customer.setPasswordChangedAt(LocalDateTime.now());
        customer.setFailedLoginAttempts(0);
        customer.setLockedUntil(null);
        customerRepository.save(customer);

        refreshTokenService.revokeAllForCustomer(customer.getCustomerId());

        otpService.recordSecurityAlert(
                customer.getCustomerId(),
                customer.getEmail(),
                "FinCore Password Changed",
                "Your FinCore password was reset and all active sessions have been signed out."
        );
    }

    /**
     * Changes an authenticated customer's password after checking their current password, then revokes
     * all refresh tokens to force re-authentication on every device.
     */
    @Transactional
    public void changePassword(Long customerId, String currentPassword, String newPassword) {
        Customer customer = getActiveCustomer(customerId);
        if (!passwordEncoder.matches(currentPassword, customer.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }

        customer.setPasswordHash(passwordEncoder.encode(newPassword));
        customer.setPasswordChangedAt(LocalDateTime.now());
        customerRepository.save(customer);

        refreshTokenService.revokeAllForCustomer(customerId);

        otpService.recordSecurityAlert(
                customerId,
                customer.getEmail(),
                "FinCore Password Updated",
                "Your password was changed successfully. All other sessions have been signed out."
        );
    }

    /** Fetches sandbox OTP/alert notifications for the email, returning an empty list if not found. */
    @Transactional(readOnly = true)
    public List<SandboxNotificationResponse> getSandboxInboxByEmail(String email) {
        String normalizedEmail = normalizeEmail(email);
        return customerRepository.findByEmailIgnoreCase(normalizedEmail)
                .map(c -> otpService.getSandboxInbox(c.getCustomerId()))
                .orElse(List.of());
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    /** Helper that attaches the current request's MDC correlation ID before writing a login audit row. */
    private void audit(
            String email,
            Long customerId,
            String outcome,
            String reason,
            String ipAddress,
            String userAgent) {

        loginAuditService.recordLoginAttempt(
                email,
                customerId,
                outcome,
                reason,
                ipAddress,
                userAgent,
                MDC.get(MDC_CORRELATION_ID)
        );
    }
}
