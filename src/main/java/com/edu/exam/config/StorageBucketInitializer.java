package com.edu.exam.config;

import com.edu.exam.storage.provider.ObjectStorageClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Tự động kiểm tra và khởi tạo bucket mặc định trên Object Storage khi ứng dụng khởi động
 * (hữu ích cho môi trường local/dev chạy MinIO; có thể tắt ở production qua auto-create-bucket=false).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StorageBucketInitializer implements ApplicationRunner {

    private final StorageProperties storageProperties;
    private final ObjectStorageClient objectStorageClient;

    @Override
    public void run(ApplicationArguments args) {
        if (!storageProperties.getS3().isAutoCreateBucket()) {
            log.info("Storage auto-create-bucket is disabled; skipping bucket bootstrap");
            return;
        }

        String bucket = storageProperties.getDefaultBucket().trim();
        try {
            objectStorageClient.ensureBucketExists(bucket);
            log.info("Verified object storage bucket '{}' via provider '{}'",
                    bucket, objectStorageClient.providerName());
        } catch (RuntimeException ex) {
            if (storageProperties.getS3().isInitFailFast()) {
                throw ex;
            }
            log.warn(
                    "Unable to initialize object storage bucket '{}' on startup (init-fail-fast=false): {}",
                    bucket,
                    ex.getMessage()
            );
        }
    }
}
