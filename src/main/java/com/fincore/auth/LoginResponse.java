
package com.fincore.auth;

/**
 * Legacy login response DTO without JWT access-token fields.
 *
 * <p><b>Previous Flow:</b> <b>Unused</b> — no references exist anywhere in Java source, tests, or
 * frontend code. It appears to be superseded by {@link TokenLoginResponse}, which carries the JWT
 * access token, token type, and expiry.</p>
 *
 * <p><b>Current Responsibility:</b> Immutable record holding basic customer identity fields,
 * {@code accountStatus}, and a status message.</p>
 *
 * <p><b>Next Flow:</b> None (unused).</p>
 */
public record LoginResponse(
        Long customerId,
        String fullName,
        String email,
        String accountStatus,
        String message
) {
}
