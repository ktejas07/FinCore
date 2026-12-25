
package com.fincore.auth;

/**
 * Unchecked exception signaling a failed login or current-password check.
 *
 * <p><b>Previous Flow:</b> Thrown by {@code AuthService} in {@code authenticate(...)},
 * {@code authenticateWithOtp(...)}, and {@code changePassword(...)} (and asserted in
 * {@code AuthServiceTest}).</p>
 *
 * <p><b>Current Responsibility:</b> Always carries the generic message
 * {@code "Invalid email or password"} regardless of whether the account is missing, unverified,
 * locked, or received a wrong password—preventing attackers from probing account state.</p>
 *
 * <p><b>Next Flow:</b> Caught by {@code GlobalExceptionHandler.handleInvalidCredentials(...)} and
 * translated into an HTTP 401 {@code ApiErrorResponse} JSON body.</p>
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid email or password");
    }
}

