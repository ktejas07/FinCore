package com.fincore.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Service managing opaque refresh tokens with SHA-256 hashing, rotation, and reuse detection.
 *
 * <p><b>Previous Flow:</b> Called by {@code AuthController} on login, OTP login, token refresh,
 * logout, and logout-all; called by {@code AuthService} to revoke all sessions after password reset
 * or password change; unit-tested in {@code RefreshTokenServiceTest}.</p>
 *
 * <p><b>Current Responsibility:</b> Generates 256-bit random tokens with {@link SecureRandom}, stores
 * only their hex-encoded SHA-256 digest (so a DB leak never exposes usable cookies), groups each
 * login chain under a shared {@code familyId}, rotates tokens on every refresh, and revokes the
 * entire token family if an already-revoked token is replayed (theft/reuse detection). The rotation
 * method uses {@code noRollbackFor = InvalidTokenException.class} so the family revocation and expiry
 * revocation updates still commit even when {@link InvalidTokenException} is thrown.</p>
 *
 * <p><b>Next Flow:</b> Reads and updates {@code REFRESH_TOKENS} via {@code RefreshTokenRepository}
 * and returns raw tokens in {@link IssuedRefreshToken} / {@link RotatedRefreshToken} to
 * {@code AuthController} (to set the {@code HttpOnly} cookie), or throws
 * {@link InvalidTokenException} handled as HTTP 401 by {@code GlobalExceptionHandler}.</p>
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final long refreshTokenDays;

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            @Value("${fincore.jwt.refresh-token-days:7}") long refreshTokenDays) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.refreshTokenDays = refreshTokenDays;
    }

    /** Returns the configured refresh-token lifetime in seconds for the cookie {@code Max-Age}. */
    public long getRefreshTokenMaxAgeSeconds() {
        return refreshTokenDays * 24 * 60 * 60;
    }

    /** Creates a brand-new refresh-token family (used on password login and OTP login). */
    @Transactional
    public IssuedRefreshToken issueToken(Long customerId, String ipAddress, String userAgent) {
        return createAndSave(customerId, UUID.randomUUID().toString(), ipAddress, userAgent);
    }

    /**
     * Validates and rotates a refresh token into a new token in the same family.
     * {@code noRollbackFor = InvalidTokenException.class} is critical: without it, throwing
     * {@link InvalidTokenException} on reuse/expiry would roll back the DB revocation!
     */
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public RotatedRefreshToken rotateToken(String rawToken, String ipAddress, String userAgent) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidTokenException("Refresh token is missing");
        }

        String tokenHash = hashToken(rawToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new InvalidTokenException("Invalid refresh token"));

        LocalDateTime now = LocalDateTime.now();

        // Reuse detection: if an already-revoked token is replayed, revoke the entire token family.
        if (existing.getRevokedAt() != null) {
            int revoked = refreshTokenRepository.revokeFamily(existing.getFamilyId(), now);
            log.warn("Refresh token reuse detected for customerId={}, familyId={}, revokedCount={}",
                    existing.getCustomerId(), existing.getFamilyId(), revoked);
            throw new InvalidTokenException("Refresh token has been revoked");
        }

        if (existing.getExpiresAt().isBefore(now)) {
            existing.setRevokedAt(now);
            refreshTokenRepository.save(existing);
            throw new InvalidTokenException("Refresh token has expired");
        }

        IssuedRefreshToken next = createAndSave(
                existing.getCustomerId(),
                existing.getFamilyId(),
                ipAddress,
                userAgent
        );

        existing.setRevokedAt(now);
        existing.setReplacedByHash(next.tokenHash());
        refreshTokenRepository.save(existing);

        return new RotatedRefreshToken(existing.getCustomerId(), next.rawToken());
    }

    /** Revokes a single refresh token on logout (no-op if missing, unknown, or already revoked). */
    @Transactional
    public void revokeToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String tokenHash = hashToken(rawToken);
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            if (token.getRevokedAt() == null) {
                token.setRevokedAt(LocalDateTime.now());
                refreshTokenRepository.save(token);
            }
        });
    }

    /** Revokes every active refresh token for a customer (logout-all, password reset/change). */
    @Transactional
    public void revokeAllForCustomer(Long customerId) {
        refreshTokenRepository.revokeAllForCustomer(customerId, LocalDateTime.now());
    }

    private IssuedRefreshToken createAndSave(
            Long customerId,
            String familyId,
            String ipAddress,
            String userAgent) {

        String rawToken = generateOpaqueToken();
        String tokenHash = hashToken(rawToken);

        RefreshToken entity = new RefreshToken();
        entity.setCustomerId(customerId);
        entity.setTokenHash(tokenHash);
        entity.setFamilyId(familyId);
        entity.setExpiresAt(LocalDateTime.now().plusDays(refreshTokenDays));
        entity.setIpAddress(truncate(ipAddress, 45));
        entity.setUserAgent(truncate(userAgent, 255));

        refreshTokenRepository.save(entity);
        return new IssuedRefreshToken(rawToken, tokenHash);
    }

    /** Generates a 32-byte (256-bit) cryptographically random URL-safe Base64 token string. */
    private String generateOpaqueToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Computes the lowercase hex SHA-256 hash stored in {@code REFRESH_TOKENS.TOKEN_HASH}. */
    static String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    private String truncate(String value, int maxLen) {
        if (value == null) return null;
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    /** Internal result containing both the cookie value ({@code rawToken}) and its DB hash. */
    public record IssuedRefreshToken(String rawToken, String tokenHash) {}

    /** Result of a successful refresh rotation returned to {@code AuthController}. */
    public record RotatedRefreshToken(Long customerId, String rawToken) {}
}
