package com.edu.exam.security.token;

import java.time.Duration;
import java.util.UUID;

/**
 * Giao diện quản lý trạng thái Refresh Token và danh sách Access Token bị thu hồi trên bộ nhớ đệm.
 */
public interface TokenStoreService {

    void storeRefreshToken(UUID userId, String jti, Duration ttl);

    boolean isRefreshTokenValid(UUID userId, String jti);

    void revokeRefreshToken(UUID userId, String jti);

    void revokeAllRefreshTokens(UUID userId);

    void blacklistAccessToken(String jti, Duration ttl);

    boolean isAccessTokenBlacklisted(String jti);
}
