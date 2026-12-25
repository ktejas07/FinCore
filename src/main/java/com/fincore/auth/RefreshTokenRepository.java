package com.fincore.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link RefreshToken} records.
 *
 * <p><b>Previous Flow:</b> Called by {@code RefreshTokenService} (and mocked in
 * {@code RefreshTokenServiceTest}).</p>
 *
 * <p><b>Current Responsibility:</b> Looks up refresh tokens by their unique SHA-256 hash and
 * performs bulk JPQL {@code @Modifying} revocations so an entire compromised token family or all
 * sessions for a customer can be invalidated in a single UPDATE query.</p>
 *
 * <p><b>Next Flow:</b> Executes SQL against the {@code REFRESH_TOKENS} table and returns the entity
 * or affected row count back to {@code RefreshTokenService}.</p>
 */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /** Finds a refresh token row by the SHA-256 hex hash of the cookie value. */
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /** Revokes all still-active tokens sharing a login {@code familyId} (used on reuse detection). */
    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revokedAt = :now WHERE rt.familyId = :familyId AND rt.revokedAt IS NULL")
    int revokeFamily(@Param("familyId") String familyId, @Param("now") LocalDateTime now);

    /** Revokes all still-active tokens belonging to a customer (logout-all, password reset/change). */
    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revokedAt = :now WHERE rt.customerId = :customerId AND rt.revokedAt IS NULL")
    int revokeAllForCustomer(@Param("customerId") Long customerId, @Param("now") LocalDateTime now);
}
