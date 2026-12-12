package com.edu.exam.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Thuộc tính cấu hình cho Transactional Outbox Relay (chu kỳ poll, batch size, retry backoff, retention).
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.outbox")
public class OutboxProperties {

    private boolean enabled = true;
    private long pollIntervalMs = 1000L;
    private int batchSize = 20;
    private int defaultMaxRetries = 5;
    private long retryBaseDelaySeconds = 5L;
    private long retryMaxDelaySeconds = 300L;
    private long staleLockTimeoutSeconds = 300L;
    private long processedRetentionDays = 14L;

    @PostConstruct
    void validate() {
        if (pollIntervalMs <= 0 || batchSize <= 0 || defaultMaxRetries <= 0) {
            throw new IllegalStateException("Outbox pollIntervalMs, batchSize and defaultMaxRetries must be positive");
        }
        if (retryBaseDelaySeconds <= 0 || retryMaxDelaySeconds < retryBaseDelaySeconds) {
            throw new IllegalStateException("Outbox retry delay bounds are invalid");
        }
        if (staleLockTimeoutSeconds <= 0 || processedRetentionDays <= 0) {
            throw new IllegalStateException("Outbox staleLockTimeoutSeconds and processedRetentionDays must be positive");
        }
    }
}
