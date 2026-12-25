
package com.fincore.auth;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Authenticated endpoint that returns the caller's identity from their verified JWT.
 *
 * <p><b>Previous Flow:</b> Called by {@code fetchCurrentUser()} in {@code frontend/src/api/authApi.js}
 * via {@code GET /api/auth/me} with an {@code Authorization: Bearer <jwt>} header. Before reaching
 * this method, Spring Security validates the JWT via {@code JwtConfig.jwtDecoder(...)} and maps its
 * {@code roles} claim to {@code ROLE_*} authorities via {@code JwtAuthenticationConfig}.</p>
 *
 * <p><b>Current Responsibility:</b> Guarded by {@code @PreAuthorize("hasRole('CUSTOMER')")}. Reads
 * identity claims directly from the injected {@link Jwt} ({@code @AuthenticationPrincipal})—avoiding
 * an extra database query on every profile check—and wraps them in {@link CurrentUserResponse}.</p>
 *
 * <p><b>Next Flow:</b> Serializes {@link CurrentUserResponse} as JSON (HTTP 200) back to the React client.</p>
 */
@RestController
@RequestMapping("/api/auth")
public class CurrentUserController {
	/** Returns customer ID, name, and email extracted from the validated Bearer JWT. */
	@PreAuthorize("hasRole('CUSTOMER')")
    @GetMapping("/me")
    public CurrentUserResponse getCurrentUser(
            @AuthenticationPrincipal Jwt jwt) {

        return new CurrentUserResponse(
                Long.valueOf(jwt.getSubject()),
                jwt.getClaimAsString("name"),
                jwt.getClaimAsString("email"),
                "Authenticated successfully"
        );
    }

    /** JSON response DTO returned by {@code GET /api/auth/me}. */
    public record CurrentUserResponse(
            Long customerId,
            String fullName,
            String email,
            String message
    ) {}
}
