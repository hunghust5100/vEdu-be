package com.edu.exam.security.token;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Triển khai lưu trữ, xác thực atomic và thu hồi Refresh Token / Access Token trên Redis.
 */
@Service
@RequiredArgsConstructor
public class RedisTokenStoreService implements TokenStoreService {

    private static final String REFRESH_KEY_PREFIX = "auth:refresh:";
    private static final String USER_REFRESH_SET_PREFIX = "auth:user-refresh:";
    private static final String BLACKLIST_KEY_PREFIX = "auth:blacklist:";
    private static final String INVALID_BEFORE_KEY_PREFIX = "auth:tokens-invalid-before:";

    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public void storeRefreshToken(UUID userId, String jti, Duration ttl) {
        if (ttl.isZero() || ttl.isNegative()) {
            return;
        }
        String refreshKey = refreshKey(jti);
        String userSetKey = userRefreshSetKey(userId);
        stringRedisTemplate.opsForValue().set(refreshKey, userId.toString(), ttl);
        stringRedisTemplate.opsForSet().add(userSetKey, jti);
        stringRedisTemplate.expire(userSetKey, ttl);
    }

    @Override
    public boolean isRefreshTokenValid(UUID userId, String jti) {
        String storedUserId = stringRedisTemplate.opsForValue().get(refreshKey(jti));
        return userId.toString().equals(storedUserId);
    }

    @Override
    public boolean consumeRefreshToken(UUID userId, String jti) {
        String storedUserId = stringRedisTemplate.opsForValue().getAndDelete(refreshKey(jti));
        stringRedisTemplate.opsForSet().remove(userRefreshSetKey(userId), jti);
        return userId.toString().equals(storedUserId);
    }

    @Override
    public void revokeRefreshToken(UUID userId, String jti) {
        stringRedisTemplate.delete(refreshKey(jti));
        stringRedisTemplate.opsForSet().remove(userRefreshSetKey(userId), jti);
    }

    @Override
    public void revokeAllRefreshTokens(UUID userId) {
        String userSetKey = userRefreshSetKey(userId);
        Set<String> jtis = stringRedisTemplate.opsForSet().members(userSetKey);
        if (jtis != null && !jtis.isEmpty()) {
            List<String> keys = jtis.stream().map(this::refreshKey).toList();
            stringRedisTemplate.delete(keys);
        }
        stringRedisTemplate.delete(userSetKey);
    }

    @Override
    public void blacklistAccessToken(String jti, Duration ttl) {
        if (ttl.isZero() || ttl.isNegative()) {
            return;
        }
        stringRedisTemplate.opsForValue().set(blacklistKey(jti), "1", ttl);
    }

    @Override
    public boolean isAccessTokenBlacklisted(String jti) {
        return Boolean.TRUE.equals(stringRedisTemplate.hasKey(blacklistKey(jti)));
    }

    @Override
    public void markTokensInvalidBefore(UUID userId, Instant cutoff, Duration ttl) {
        if (ttl.isZero() || ttl.isNegative()) {
            return;
        }
        stringRedisTemplate.opsForValue().set(
                invalidBeforeKey(userId),
                String.valueOf(cutoff.toEpochMilli()),
                ttl
        );
    }

    @Override
    public boolean isTokenIssuedBeforeCutoff(UUID userId, Instant issuedAt) {
        String rawCutoff = stringRedisTemplate.opsForValue().get(invalidBeforeKey(userId));
        if (rawCutoff == null || rawCutoff.isBlank()) {
            return false;
        }
        try {
            long cutoffMs = Long.parseLong(rawCutoff);
            return issuedAt.toEpochMilli() <= cutoffMs;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private String refreshKey(String jti) {
        return REFRESH_KEY_PREFIX + jti;
    }

    private String userRefreshSetKey(UUID userId) {
        return USER_REFRESH_SET_PREFIX + userId;
    }

    private String blacklistKey(String jti) {
        return BLACKLIST_KEY_PREFIX + jti;
    }

    private String invalidBeforeKey(UUID userId) {
        return INVALID_BEFORE_KEY_PREFIX + userId;
    }
}
