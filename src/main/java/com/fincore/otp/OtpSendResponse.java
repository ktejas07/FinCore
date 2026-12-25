package com.fincore.otp;

/**
 * Immutable response DTO returned after an OTP is generated and queued for delivery.
 *
 * <p><b>Previous Flow:</b> Built and returned by {@link OtpService#sendOtpToDestination} for
 * callers including {@link OtpController}, {@code AuthService}, {@code BeneficiaryServiceImpl},
 * {@code CustomerController}, and {@code CustomerService}.
 *
 * <p><b>Current Responsibility:</b> Uses a Java {@code record} to expose only safe metadata
 * ({@code otpId}, {@code maskedDestination}, {@code expiresInSeconds}, and status {@code message})
 * without ever leaking the raw OTP code or full email/phone number.
 *
 * <p><b>Next Flow:</b> Serialized to JSON in HTTP responses consumed by the React client (or wrapped
 * inside auth/beneficiary/customer API responses).
 */
public record OtpSendResponse(
        Long otpId,
        String maskedDestination,
        long expiresInSeconds,
        String message
) {}
