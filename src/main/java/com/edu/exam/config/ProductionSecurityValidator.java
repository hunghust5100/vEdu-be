package com.edu.exam.config;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra fail-fast các cấu hình bảo mật nhạy cảm khi ứng dụng chạy với profile {@code prod}.
 */
@Component
@RequiredArgsConstructor
public class ProductionSecurityValidator {

    static final String DEFAULT_JWT_SECRET = "exam-dev-super-secret-key-change-in-production-min-32-bytes";
    static final String DEFAULT_AI_API_KEY = "change-me-admin-key";
    static final String DEFAULT_AI_CLIENT_API_KEY = "change-me-client-key";
    static final String DEFAULT_AI_WEBHOOK_SECRET = "exam-ocr-webhook-secret-change-in-production";
    static final String DEFAULT_S3_SECRET_KEY = "minioadmin123";
    static final String DEFAULT_ADMIN_PASSWORD = "admin";
    static final int MIN_JWT_SECRET_BYTES = 32;
    static final int MIN_BOOTSTRAP_ADMIN_PASSWORD_LENGTH = 12;

    private final Environment environment;
    private final JwtProperties jwtProperties;
    private final AiServiceProperties aiServiceProperties;
    private final StorageProperties storageProperties;
    private final AdminBootstrapProperties adminBootstrapProperties;

    @Value("${app.seed-demo-users.enabled:true}")
    private boolean seedDemoUsersEnabled;

    @PostConstruct
    void validate() {
        if (!environment.matchesProfiles("prod")) {
            return;
        }

        List<String> violations = new ArrayList<>();

        String jwtSecret = jwtProperties.getSecret();
        if (jwtSecret == null
                || jwtSecret.isBlank()
                || jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_JWT_SECRET_BYTES
                || DEFAULT_JWT_SECRET.equals(jwtSecret)) {
            violations.add("app.jwt.secret must be overridden with a non-default secret of at least 32 bytes");
        }

        String aiApiKey = aiServiceProperties.getApiKey();
        if (aiApiKey == null
                || aiApiKey.isBlank()
                || DEFAULT_AI_API_KEY.equals(aiApiKey)
                || DEFAULT_AI_CLIENT_API_KEY.equals(aiApiKey)) {
            violations.add("app.ai-service.api-key must be overridden with a non-default secret");
        }

        String aiWebhookSecret = aiServiceProperties.getWebhookSecret();
        if (aiWebhookSecret == null
                || aiWebhookSecret.isBlank()
                || DEFAULT_AI_WEBHOOK_SECRET.equals(aiWebhookSecret)) {
            violations.add("app.ai-service.webhook-secret must be overridden with a non-default secret");
        }

        String s3SecretKey = storageProperties.getS3() != null ? storageProperties.getS3().getSecretKey() : null;
        if (s3SecretKey == null || s3SecretKey.isBlank() || DEFAULT_S3_SECRET_KEY.equals(s3SecretKey)) {
            violations.add("app.storage.s3.secret-key must be overridden with a non-default secret");
        }

        if (seedDemoUsersEnabled) {
            violations.add("app.seed-demo-users.enabled must be false in production");
        }

        if (adminBootstrapProperties.isEnabled()) {
            String adminPassword = adminBootstrapProperties.getPassword();
            if (adminPassword == null
                    || adminPassword.isBlank()
                    || DEFAULT_ADMIN_PASSWORD.equals(adminPassword)
                    || adminPassword.length() < MIN_BOOTSTRAP_ADMIN_PASSWORD_LENGTH) {
                violations.add(
                        "app.bootstrap-admin.password must be non-default and at least 12 characters when bootstrap admin is enabled"
                );
            }
        }

        if (!violations.isEmpty()) {
            throw new IllegalStateException(
                    "Unsafe production configuration detected:\n - " + String.join("\n - ", violations)
            );
        }
    }

    void setSeedDemoUsersEnabled(boolean seedDemoUsersEnabled) {
        this.seedDemoUsersEnabled = seedDemoUsersEnabled;
    }
}
