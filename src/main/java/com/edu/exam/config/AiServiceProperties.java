package com.edu.exam.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Thuộc tính cấu hình kết nối giữa {@code backend-service} và {@code ai-service} (OCR API & Webhook HMAC).
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.ai-service")
public class AiServiceProperties {

    private String baseUrl = "http://localhost:8001";
    private String apiKey = "";
    private String webhookSecret = "";
    private long connectTimeoutSeconds = 10;
    private long readTimeoutSeconds = 300;
    private long presignedFileTtlSeconds = 3600;

    @PostConstruct
    void validate() {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException("app.ai-service.base-url must not be blank");
        }
        if (connectTimeoutSeconds <= 0 || readTimeoutSeconds <= 0 || presignedFileTtlSeconds <= 0) {
            throw new IllegalStateException("app.ai-service timeout and TTL values must be positive");
        }
    }
}
