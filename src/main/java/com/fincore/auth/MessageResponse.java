package com.fincore.auth;

/**
 * Minimal JSON response DTO wrapping a single status message.
 *
 * <p><b>Previous Flow:</b> Constructed and returned by {@code AuthController} endpoints that do not
 * return tokens or OTP metadata: {@code logout}, {@code logoutAll}, {@code verifyRegistration},
 * {@code resetPassword}, and {@code changePassword}.</p>
 *
 * <p><b>Current Responsibility:</b> Gives the frontend a consistent {@code {"message": "..."}} JSON
 * payload for simple confirmation responses.</p>
 *
 * <p><b>Next Flow:</b> Serialized to JSON (HTTP 200) and returned to {@code frontend/src/api/authApi.js}.</p>
 */
public record MessageResponse(String message) {}
