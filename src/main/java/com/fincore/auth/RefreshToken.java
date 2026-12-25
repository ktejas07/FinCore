package com.fincore.auth;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * JPA entity representing a hashed refresh token row in the {@code REFRESH_TOKENS} table.
 *
 * <p><b>Previous Flow:</b> Created, queried, and updated by {@code RefreshTokenService} (and
 * constructed in {@code RefreshTokenServiceTest}).</p>
 *
 * <p><b>Current Responsibility:</b> Tracks refresh-token rotation and revocation state:
 * {@code tokenHash} holds the unique 64-char hex SHA-256 digest (never the raw cookie value),
 * {@code familyId} links all rotations from a single login so reuse detection can revoke the whole
 * chain, {@code replacedByHash} records rotation lineage, and {@code revokedAt} marks invalidated
 * tokens. Client IP and User-Agent are stored for session forensics.</p>
 *
 * <p><b>Next Flow:</b> Persisted and queried via {@code RefreshTokenRepository} against the
 * {@code REFRESH_TOKENS} table.</p>
 */
@Entity
@Table(name = "REFRESH_TOKENS")
public class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "TOKEN_ID")
    private Long tokenId;

    @Column(name = "CUSTOMER_ID", nullable = false)
    private Long customerId;

    @Column(name = "TOKEN_HASH", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "FAMILY_ID", nullable = false, length = 36)
    private String familyId;

    @Column(name = "EXPIRES_AT", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "REVOKED_AT")
    private LocalDateTime revokedAt;

    @Column(name = "REPLACED_BY_HASH", length = 64)
    private String replacedByHash;

    @Column(name = "IP_ADDRESS", length = 45)
    private String ipAddress;

    @Column(name = "USER_AGENT", length = 255)
    private String userAgent;

    @Column(name = "CREATED_AT", nullable = false)
    private LocalDateTime createdAt;

    protected RefreshToken() {
    }

    /** Auto-populates {@code createdAt} when a new token row is first inserted. */
    @PrePersist
    void prePersist() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getTokenId() {
        return tokenId;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    public String getFamilyId() {
        return familyId;
    }

    public void setFamilyId(String familyId) {
        this.familyId = familyId;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public LocalDateTime getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(LocalDateTime revokedAt) {
        this.revokedAt = revokedAt;
    }

    public String getReplacedByHash() {
        return replacedByHash;
    }

    public void setReplacedByHash(String replacedByHash) {
        this.replacedByHash = replacedByHash;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
