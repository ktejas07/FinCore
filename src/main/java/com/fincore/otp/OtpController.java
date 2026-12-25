package com.fincore.otp;

import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for authenticated customer OTP and sandbox inbox endpoints.
 *
 * <p><b>Previous Flow:</b> HTTP requests from the React client ({@code frontend/src/api/otpApi.js}
 * used by {@code OpenAccountWizard}, {@code BeneficiariesPage}, {@code DashboardPage}, and
 * {@code ProfilePage}) pass through {@code CorrelationIdFilter}, {@code SecurityConfig}'s JWT
 * filter chain, and {@code LoginRateLimitInterceptor} (via {@code WebConfig}) before reaching here.
 *
 * <p><b>Current Responsibility:</b> Exposes {@code /api/otp/**} endpoints restricted to
 * {@code ROLE_CUSTOMER} via class-level {@code @PreAuthorize("hasRole('CUSTOMER')")}. Extracts the
 * customer ID from the verified JWT subject ({@code @AuthenticationPrincipal Jwt}) so callers
 * can never act on another customer's OTPs, and validates request payloads with {@code @Valid}.
 *
 * <p><b>Next Flow:</b> Delegates all OTP generation, verification, and sandbox inbox lookup logic
 * to {@link OtpService}, returning JSON DTO responses (or propagating exceptions to
 * {@code GlobalExceptionHandler}).
 */
@RestController
@RequestMapping("/api/otp")
@PreAuthorize("hasRole('CUSTOMER')")
public class OtpController {

    private final OtpService otpService;

    public OtpController(OtpService otpService) {
        this.otpService = otpService;
    }

    // Sends a 6-digit KYC verification OTP needed before opening a new bank account.
    @PostMapping("/kyc/send")
    public OtpSendResponse sendKycOtp(@AuthenticationPrincipal Jwt jwt) {
        return otpService.sendKycOtp(Long.valueOf(jwt.getSubject()));
    }

    // Validates the submitted KYC OTP; marks it verified so account creation can later consume it.
    @PostMapping("/kyc/verify")
    public OtpVerifyResponse verifyKycOtp(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody OtpVerifyRequest request) {
        return otpService.verifyKycOtp(Long.valueOf(jwt.getSubject()), request);
    }

    // Sends an OTP required to activate a newly added beneficiary.
    @PostMapping("/beneficiary/send")
    public OtpSendResponse sendBeneficiaryOtp(@AuthenticationPrincipal Jwt jwt) {
        return otpService.sendBeneficiaryOtp(Long.valueOf(jwt.getSubject()));
    }

    // Sends an OTP required to unfreeze a frozen bank account.
    @PostMapping("/unfreeze/send")
    public OtpSendResponse sendUnfreezeOtp(@AuthenticationPrincipal Jwt jwt) {
        return otpService.sendUnfreezeOtp(Long.valueOf(jwt.getSubject()));
    }

    // Returns the last 10 sandbox-delivered messages for the logged-in customer (dev/demo visibility).
    @GetMapping("/sandbox-inbox")
    public List<SandboxNotificationResponse> getSandboxInbox(@AuthenticationPrincipal Jwt jwt) {
        return otpService.getSandboxInbox(Long.valueOf(jwt.getSubject()));
    }
}
