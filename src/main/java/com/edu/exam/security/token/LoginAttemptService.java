package com.edu.exam.security.token;

import java.util.UUID;

/**
 * Giao diện theo dõi số lần đăng nhập sai liên tiếp và trạng thái khóa tạm thời của tài khoản.
 */
public interface LoginAttemptService {

    void checkNotTemporarilyLocked(UUID userId);

    void recordFailedLogin(UUID userId);

    void resetFailures(UUID userId);

    void unlock(UUID userId);
}
