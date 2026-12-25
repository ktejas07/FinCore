package com.fincore.otp;

/**
 * Unchecked exception thrown when a customer hits OTP resend cooldown or hourly send limits.
 *
 * <p><b>Previous Flow:</b> Thrown by {@link OtpService#sendOtpToDestination} when the 30-second
 * resend cooldown has not elapsed or the 5-OTPs-per-hour cap is reached.
 *
 * <p><b>Current Responsibility:</b> Carries both a user-facing message and
 * {@code retryAfterSeconds} so the API can tell clients exactly how long to wait before retrying.
 *
 * <p><b>Next Flow:</b> Caught by {@code GlobalExceptionHandler#handleOtpRateLimit}, which returns
 * HTTP {@code 429 Too Many Requests} with a {@code Retry-After} header and {@code ApiErrorResponse}.
 */
public class OtpRateLimitException extends RuntimeException {

    private final long retryAfterSeconds;

    public OtpRateLimitException(String message, long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
