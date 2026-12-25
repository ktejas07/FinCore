package com.fincore.auth;

import com.fincore.customer.Customer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

/**
 * Service that mints signed HS256 JWT access tokens for authenticated customers.
 *
 * <p><b>Previous Flow:</b> Called by {@code AuthController} after successful password login
 * ({@code /api/auth/login}), OTP login ({@code /api/auth/login/otp/verify}), or token refresh
 * ({@code /api/auth/refresh}).</p>
 *
 * <p><b>Current Responsibility:</b> Looks up the customer's assigned RBAC roles from
 * {@code CUSTOMER_ROLES} (defaulting to {@code CUSTOMER} if none are stored), builds a short-lived
 * {@link JwtClaimsSet} containing issuer, unique token ID ({@code jti}), numeric {@code sub}
 * (customer ID), issued/expiry times, {@code email}, {@code name}, and {@code roles}, and signs it
 * with HS256 using the {@link JwtEncoder} bean from {@code JwtConfig}. Short expiry
 * ({@code fincore.jwt.access-token-minutes}, 15 min in {@code application.properties}) limits the
 * blast radius if an access token is leaked.</p>
 *
 * <p><b>Next Flow:</b> Returns the compact JWT string to {@code AuthController}, which embeds it in
 * {@link TokenLoginResponse} for the React client to keep in memory and send as a Bearer token.</p>
 */
@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final CustomerRoleRepository customerRoleRepository;
    private final String issuer;
    private final long accessTokenMinutes;

    public JwtService(
            JwtEncoder jwtEncoder,
            CustomerRoleRepository customerRoleRepository,
            @Value("${fincore.jwt.issuer}") String issuer,
            @Value("${fincore.jwt.access-token-minutes}") long accessTokenMinutes) {

        this.jwtEncoder = jwtEncoder;
        this.customerRoleRepository = customerRoleRepository;
        this.issuer = issuer;
        this.accessTokenMinutes = accessTokenMinutes;
    }

    /** Returns the configured access-token lifetime in seconds for the login JSON response. */
    public long getAccessTokenExpirySeconds() {
        return accessTokenMinutes * 60;
    }

    /**
     * Generates a signed HS256 JWT access token embedding the customer's ID, identity claims,
     * and RBAC roles.
     */
    public String generateAccessToken(Customer customer) {
        Instant now = Instant.now();

        List<String> roles = customerRoleRepository.findByCustomerId(customer.getCustomerId())
                .stream()
                .map(CustomerRole::getRoleName)
                .toList();

        // Fallback so JwtConfig's non-empty "roles" claim check still passes if role rows are missing.
        if (roles.isEmpty()) {
            roles = List.of("CUSTOMER");
        }

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .id(UUID.randomUUID().toString())
                .subject(customer.getCustomerId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(accessTokenMinutes, ChronoUnit.MINUTES))
                .claim("email", customer.getEmail())
                .claim("name", customer.getFullName())
                .claim("roles", roles)
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();

        return jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims)
        ).getTokenValue();
    }
}
