package com.edu.exam.security.token;

import com.edu.exam.config.LoginLockoutProperties;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Triển khai đếm số lần nhập sai mật khẩu và khóa tạm thời tài khoản trên Redis.
 */
@Service
@RequiredArgsConstructor
public class RedisLoginAttemptService implements LoginAttemptService {

    private static final String FAIL_KEY_PREFIX = "auth:login-fail:";
    private static final String LOCK_KEY_PREFIX = "auth:login-lock:";

    private final StringRedisTemplate stringRedisTemplate;
    private final LoginLockoutProperties properties;

    @Override
    public void checkNotTemporarilyLocked(UUID userId) {
        Long remainingSeconds = stringRedisTemplate.getExpire(lockKey(userId), TimeUnit.SECONDS);
        if (remainingSeconds != null && remainingSeconds > 0) {
            throw new AppException(
                    ErrorCode.AUTH_ACCOUNT_TEMPORARILY_LOCKED,
                    formatLockMessage(remainingSeconds)
            );
        }
    }

    @Override
    public void recordFailedLogin(UUID userId) {
        String failKey = failKey(userId);
        Long attempts = stringRedisTemplate.opsForValue().increment(failKey);
        long count = attempts != null ? attempts : 1L;

        if (count >= properties.getMaxAttempts()) {
            Duration lockDuration = Duration.ofMinutes(properties.getLockDurationMinutes());
            stringRedisTemplate.opsForValue().set(lockKey(userId), "1", lockDuration);
            stringRedisTemplate.delete(failKey);
            throw new AppException(
                    ErrorCode.AUTH_ACCOUNT_TEMPORARILY_LOCKED,
                    formatLockMessage(lockDuration.toSeconds())
            );
        }

        stringRedisTemplate.expire(failKey, Duration.ofMinutes(properties.getFailWindowMinutes()));
    }

    @Override
    public void resetFailures(UUID userId) {
        stringRedisTemplate.delete(failKey(userId));
    }

    @Override
    public void unlock(UUID userId) {
        stringRedisTemplate.delete(List.of(failKey(userId), lockKey(userId)));
    }

    private String formatLockMessage(long remainingSeconds) {
        long remainingMinutes = Math.max(1L, (remainingSeconds + 59L) / 60L);
        return "Account is temporarily locked due to too many failed login attempts. Try again in "
                + remainingMinutes
                + " minute(s)";
    }

    private String failKey(UUID userId) {
        return FAIL_KEY_PREFIX + userId;
    }

    private String lockKey(UUID userId) {
        return LOCK_KEY_PREFIX + userId;
    }
}
