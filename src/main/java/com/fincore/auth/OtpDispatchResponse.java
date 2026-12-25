package com.fincore.auth;

/**
 * Response DTO returned when an OTP dispatch flow is requested.
 *
 * <p><b>Previous Flow:</b> Built by {@code AuthService} in {@code sendLoginOtp(...)},
 * {@code resendRegistrationVerification(...)}, and {@code initiatePasswordReset(...)}, and returned
 * through {@code AuthController} ({@code /login/otp/send}, {@code /resend-verification},
 * {@code /forgot-password}).</p>
 *
 * <p><b>Current Responsibility:</b> Returns the generic user-facing {@code message} plus the
 * {@code otpId} reference (or {@code null} when no matching eligible account exists, keeping the
 * message text enumeration-safe).</p>
 *
 * <p><b>Next Flow:</b> Serialized as JSON (HTTP 200) to {@code frontend/src/api/authApi.js}, where the
 * UI submits {@code otpId} alongside the user's 6-digit code in the follow-up verify request.</p>
 */
public record OtpDispatchResponse(
        Long otpId,
        String message
) {}
