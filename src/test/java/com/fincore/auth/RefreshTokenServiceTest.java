package com.fincore.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private RefreshTokenService refreshTokenService;

    @BeforeEach
    void setUp() {
        refreshTokenService = new RefreshTokenService(refreshTokenRepository, 7);
    }

    @Test
    void rotateToken_shouldRevokeOldTokenAndIssueReplacementInSameFamily() {
        String oldRaw = "old-token-value";
        RefreshToken existing = new RefreshToken();
        existing.setCustomerId(1L);
        existing.setFamilyId("family-123");
        existing.setTokenHash(RefreshTokenService.hashToken(oldRaw));
        existing.setExpiresAt(LocalDateTime.now().plusDays(5));

        when(refreshTokenRepository.findByTokenHash(existing.getTokenHash()))
                .thenReturn(Optional.of(existing));

        RefreshTokenService.RotatedRefreshToken rotated =
                refreshTokenService.rotateToken(oldRaw, "127.0.0.1", "JUnit");

        assertEquals(1L, rotated.customerId());
        assertNotEquals(oldRaw, rotated.rawToken());
        assertNotNull(existing.getRevokedAt());
        assertNotNull(existing.getReplacedByHash());
        verify(refreshTokenRepository, times(2)).save(any(RefreshToken.class));
    }

    @Test
    void rotateToken_shouldRevokeEntireFamilyWhenRevokedTokenReused() {
        String stolenRaw = "reused-token-value";
        RefreshToken revoked = new RefreshToken();
        revoked.setCustomerId(1L);
        revoked.setFamilyId("family-compromised");
        revoked.setTokenHash(RefreshTokenService.hashToken(stolenRaw));
        revoked.setExpiresAt(LocalDateTime.now().plusDays(5));
        revoked.setRevokedAt(LocalDateTime.now().minusMinutes(2));

        when(refreshTokenRepository.findByTokenHash(revoked.getTokenHash()))
                .thenReturn(Optional.of(revoked));

        assertThrows(InvalidTokenException.class,
                () -> refreshTokenService.rotateToken(stolenRaw, "10.0.0.9", "Attacker"));
        verify(refreshTokenRepository).revokeFamily(eq("family-compromised"), any(LocalDateTime.class));
    }
}
