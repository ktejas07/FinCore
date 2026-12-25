
package com.fincore.auth;

/**
 * Response DTO returned whenever a fresh JWT access token is issued.
 *
 * <p><b>Previous Flow:</b> Constructed and returned by {@code AuthController} in {@code login},
 * {@code verifyLoginOtp}, and {@code refresh} (the companion refresh token is sent separately in the
 * {@code HttpOnly} {@code fincore_refresh} cookie, never in this JSON body).</p>
 *
 * <p><b>Current Responsibility:</b> Delivers the short-lived Bearer JWT, its type ({@code "Bearer"}),
 * lifetime in seconds, basic customer profile fields for the UI cache, and a status message.</p>
 *
 * <p><b>Next Flow:</b> Serialized as JSON (HTTP 200) to {@code frontend/src/api/authApi.js}, where
 * {@code saveSession(...)} keeps the access token in memory only (not {@code localStorage}).</p>
 */
public record TokenLoginResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        Long customerId,
        String fullName,
        String email,
        String message
) {
}
