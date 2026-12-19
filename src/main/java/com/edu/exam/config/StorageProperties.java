package com.edu.exam.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Thuộc tính cấu hình cho hệ thống lưu trữ tệp tin Object Storage chuẩn S3 (MinIO, AWS S3, R2...).
 */
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.storage")
public class StorageProperties {

    private String provider = "s3";
    private String defaultBucket = "exam-files";
    private long presignedDownloadTtlSeconds = 900;
    private long maxPresignedDownloadTtlSeconds = 3600;
    private long presignedUploadTtlSeconds = 600;
    private long maxFileSizeBytes = 104_857_600L;
    private CleanupProperties cleanup = new CleanupProperties();
    private S3Properties s3 = new S3Properties();

    @Getter
    @Setter
    public static class CleanupProperties {

        private boolean enabled = true;
        private long pendingExpirationHours = 24;
        private long fixedDelayMs = 3_600_000L;
    }

    @Getter
    @Setter
    public static class S3Properties {

        private String endpoint = "http://localhost:9000";
        private String publicEndpoint = "";
        private String internalPresignEndpoint = "";
        private String region = "us-east-1";
        private String accessKey = "";
        private String secretKey = "";
        private boolean pathStyleAccess = true;
        private boolean autoCreateBucket = true;
        private boolean initFailFast = false;

        /**
         * Trả về endpoint dùng để ký Presigned URL (ưu tiên publicEndpoint nếu được cấu hình).
         */
        public String resolvePublicEndpoint() {
            if (publicEndpoint != null && !publicEndpoint.isBlank()) {
                return publicEndpoint.trim();
            }
            return endpoint != null ? endpoint.trim() : "";
        }

        /**
         * Trả về endpoint dùng để ký Presigned URL gửi sang dịch vụ nội bộ trong Docker (ví dụ {@code ai-service}).
         */
        public String resolveInternalPresignEndpoint() {
            if (internalPresignEndpoint != null && !internalPresignEndpoint.isBlank()) {
                return internalPresignEndpoint.trim();
            }
            return resolvePublicEndpoint();
        }
    }

    @PostConstruct
    void validate() {
        if (provider == null || provider.isBlank()) {
            throw new IllegalStateException("app.storage.provider must not be blank");
        }
        if (defaultBucket == null || defaultBucket.isBlank()) {
            throw new IllegalStateException("app.storage.default-bucket must not be blank");
        }
        if (presignedDownloadTtlSeconds <= 0
                || maxPresignedDownloadTtlSeconds <= 0
                || presignedUploadTtlSeconds <= 0) {
            throw new IllegalStateException("Storage presigned URL TTL seconds must be positive");
        }
        if (presignedDownloadTtlSeconds > maxPresignedDownloadTtlSeconds) {
            throw new IllegalStateException(
                    "app.storage.presigned-download-ttl-seconds must not exceed max-presigned-download-ttl-seconds"
            );
        }
        if (maxFileSizeBytes <= 0) {
            throw new IllegalStateException("app.storage.max-file-size-bytes must be positive");
        }
        if (cleanup.getPendingExpirationHours() <= 0 || cleanup.getFixedDelayMs() <= 0) {
            throw new IllegalStateException("Storage cleanup properties must be positive");
        }
        if ("s3".equalsIgnoreCase(provider.trim())) {
            if (s3.getRegion() == null || s3.getRegion().isBlank()) {
                throw new IllegalStateException("app.storage.s3.region must not be blank");
            }
            boolean hasAccessKey = s3.getAccessKey() != null && !s3.getAccessKey().isBlank();
            boolean hasSecretKey = s3.getSecretKey() != null && !s3.getSecretKey().isBlank();
            if (hasAccessKey != hasSecretKey) {
                throw new IllegalStateException(
                        "Both app.storage.s3.access-key and app.storage.s3.secret-key must be set together"
                );
            }
        }
    }
}
