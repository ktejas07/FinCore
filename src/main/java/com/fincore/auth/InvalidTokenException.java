package com.fincore.auth;

/**
 * Unchecked exception signaling a missing, unknown, expired, or revoked refresh token (or an
 * inactive account encountered during token refresh/password change).
 *
 * <p><b>Previous Flow:</b> Thrown by {@code RefreshTokenService.rotateToken(...)} and
 * {@code AuthService.getActiveCustomer(...)} (and asserted in {@code RefreshTokenServiceTest}).</p>
 *
 * <p><b>Current Responsibility:</b> Signals auth-token failure cleanly; importantly,
 * {@code RefreshTokenService.rotateToken(...)} excludes it from transaction rollback
 * ({@code noRollbackFor = InvalidTokenException.class}) so token revocation persists in the DB.</p>
 *
 * <p><b>Next Flow:</b> Caught by {@code GlobalExceptionHandler.handleInvalidToken(...)} and returned
 * as an HTTP 401 {@code ApiErrorResponse} JSON body.</p>
 */
public class InvalidTokenException extends RuntimeException {
    public InvalidTokenException(String message) {
        super(message);
    }
}
