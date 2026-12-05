package com.edu.exam.security.token;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Giao diện quản lý trạng thái Refresh Token, Access Token Blacklist và mốc thu hồi token trên bộ nhớ đệm.
 */
public interface TokenStoreService {

    void storeRefreshToken(UUID userId, String jti, Duration ttl);

    boolean isRefreshTokenValid(UUID userId, String jti);

    boolean consumeRefreshToken(UUID userId, String jti);

    void revokeRefreshToken(UUID userId, String jti);

    void revokeAllRefreshTokens(UUID userId);

    void blacklistAccessToken(String jti, Duration ttl);

    boolean isAccessTokenBlacklisted(String jti);

    void markTokensInvalidBefore(UUID userId, Instant cutoff, Duration ttl);

    boolean isTokenIssuedBeforeCutoff(UUID userId, Instant issuedAt);
}
