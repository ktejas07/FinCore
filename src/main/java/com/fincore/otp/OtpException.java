package com.fincore.otp;

/**
 * Unchecked domain exception for invalid, expired, reused, or missing OTP operations.
 *
 * <p><b>Previous Flow:</b> Thrown by {@link OtpService} during OTP send/verify/consume checks and
 * by {@code AuthService} when registration verification or password reset requests are invalid.
 *
 * <p><b>Current Responsibility:</b> Represents OTP business-rule failures cleanly using an
 * unchecked {@link RuntimeException} so callers don't need boilerplate checked-exception handling
 * and Spring {@code @Transactional} methods automatically roll back on failure.
 *
 * <p><b>Next Flow:</b> Caught by {@code GlobalExceptionHandler#handleOtpException}, which returns
 * an HTTP {@code 400 Bad Request} JSON {@code ApiErrorResponse}.
 */
public class OtpException extends RuntimeException {
    public OtpException(String message) {
        super(message);
    }
}
