package com.edu.exam.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Thuộc tính cấu hình tài khoản ADMIN khởi tạo mặc định khi hệ thống chưa có ADMIN.
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.bootstrap-admin")
public class AdminBootstrapProperties {

    private boolean enabled = true;
    private String username = "admin";
    private String email = "admin@exam.local";
    private String password = "admin";
    private String fullName = "System Administrator";
}
