package com.fincore.otp;

/**
 * Immutable response DTO confirming the result of an OTP verification request.
 *
 * <p><b>Previous Flow:</b> Returned by {@link OtpService#verifyOtp} and
 * {@link OtpService#verifyKycOtp} to {@link OtpController#verifyKycOtp}.
 *
 * <p><b>Current Responsibility:</b> Provides a minimal JSON contract ({@code otpId},
 * {@code verified} flag, and human-readable {@code message}) so clients know they can proceed
 * to the next step (e.g., submitting the KYC account creation request).
 *
 * <p><b>Next Flow:</b> Serialized to JSON in the HTTP {@code 200 OK} response sent to the React
 * client ({@code OpenAccountWizard}).
 */
public record OtpVerifyResponse(
        Long otpId,
        boolean verified,
        String message
) {}
