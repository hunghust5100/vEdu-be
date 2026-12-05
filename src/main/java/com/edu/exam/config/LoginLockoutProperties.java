package com.edu.exam.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Thuộc tính cấu hình cơ chế khóa tạm thời khi người dùng nhập sai mật khẩu liên tiếp.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.security.login-lockout")
public class LoginLockoutProperties {

    private int maxAttempts = 5;
    private long lockDurationMinutes = 30;
    private long failWindowMinutes = 30;

    @PostConstruct
    void validate() {
        if (maxAttempts <= 0 || lockDurationMinutes <= 0 || failWindowMinutes <= 0) {
            throw new IllegalStateException("Login lockout properties must be positive");
        }
    }
}
