
package com.fincore.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import java.util.Base64;
import java.util.List;

/**
 * Cryptographic and validation configuration for HS256 JWT access tokens.
 *
 * <p><b>Previous Flow:</b> Loaded automatically by Spring Boot at startup. Reads
 * {@code fincore.jwt.secret} (Base64-encoded, backed by {@code FINCORE_JWT_SECRET}) and
 * {@code fincore.jwt.issuer} from {@code application.properties}.</p>
 *
 * <p><b>Current Responsibility:</b> Defines three beans for symmetric HMAC-SHA256 (HS256) JWTs:
 * <ul>
 *   <li>{@link #jwtSecretKey(String)} — decodes the Base64 secret and enforces a 32-byte (256-bit)
 *       minimum key length required for strong HS256 signing.</li>
 *   <li>{@link #jwtEncoder(SecretKey)} — signs newly issued tokens using Nimbus.</li>
 *   <li>{@link #jwtDecoder(SecretKey, String)} — verifies token signatures, standard time/issuer
 *       claims, and FinCore's required identity claims ({@code sub}, {@code email}, {@code name},
 *       {@code roles}).</li>
 * </ul></p>
 *
 * <p><b>Next Flow:</b> {@code JwtEncoder} is injected into {@code JwtService} to mint access tokens.
 * {@code JwtDecoder} is used automatically by Spring Security's OAuth2 Resource Server filter chain
 * (configured in {@code SecurityConfig}) on every authenticated API request.</p>
 */
@Configuration
public class JwtConfig {

    /** Builds the shared HMAC-SHA256 {@link SecretKey} from Base64 config, rejecting weak keys (&lt; 32 bytes). */
    @Bean
    public SecretKey jwtSecretKey(
            @Value("${fincore.jwt.secret}") String secret) {

        byte[] keyBytes = Base64.getDecoder().decode(secret);

        if (keyBytes.length < 32) {
            throw new IllegalArgumentException(
                    "JWT secret must contain at least 32 bytes");
        }

        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    /** Creates the Nimbus JWT encoder that signs HS256 tokens using the configured secret key. */
    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {

        return new NimbusJwtEncoder(
                new ImmutableSecret<>(jwtSecretKey.getEncoded()));
    }

    /**
     * Creates the Nimbus JWT decoder that verifies HS256 signatures, issuer/expiry timestamps,
     * and FinCore-specific required claims before a request is treated as authenticated.
     */
    @Bean
    public JwtDecoder jwtDecoder(
            SecretKey jwtSecretKey,
            @Value("${fincore.jwt.issuer}") String issuer) {

        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(jwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        // Standard checks: valid issuer plus exp/nbf timestamps (with default clock skew).
        OAuth2TokenValidator<Jwt> issuerValidator =
                JwtValidators.createDefaultWithIssuer(issuer);

        // Extra domain check: ensure subject is a positive numeric customer ID and profile/role claims exist.
        OAuth2TokenValidator<Jwt> requiredClaimsValidator = jwt -> {

            boolean validSubject =
                    jwt.getSubject() != null &&
                    jwt.getSubject().matches("[1-9][0-9]*");

            boolean validEmail =
                    jwt.getClaimAsString("email") != null &&
                    !jwt.getClaimAsString("email").isBlank();

            boolean validName =
                    jwt.getClaimAsString("name") != null &&
                    !jwt.getClaimAsString("name").isBlank();

            List<String> roles = jwt.getClaimAsStringList("roles");

            boolean validRoles =
                    roles != null && !roles.isEmpty();

            if (validSubject && validEmail &&
                    validName && validRoles) {

                return OAuth2TokenValidatorResult.success();
            }

            OAuth2Error error = new OAuth2Error(
                    "invalid_token",
                    "JWT is missing required identity claims",
                    null
            );

            return OAuth2TokenValidatorResult.failure(error);
        };

        OAuth2TokenValidator<Jwt> combinedValidator =
                new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
                        issuerValidator,
                        requiredClaimsValidator
                );

        decoder.setJwtValidator(combinedValidator);

        return decoder;
    }
}
