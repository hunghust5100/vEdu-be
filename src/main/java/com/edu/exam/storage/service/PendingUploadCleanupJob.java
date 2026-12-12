package com.edu.exam.storage.service;

import com.edu.exam.config.StorageProperties;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.StoredFile;
import com.edu.exam.storage.provider.ObjectStorageClient;
import com.edu.exam.storage.repository.StoredFileRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tác vụ định kỳ dọn dẹp các bản ghi {@code PENDING_UPLOAD} quá hạn (client xin Presigned URL nhưng không xác nhận)
 * kèm xóa đối tượng mồ côi trên Object Storage nếu tồn tại.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.storage.cleanup.enabled", havingValue = "true", matchIfMissing = true)
public class PendingUploadCleanupJob {

    private static final int BATCH_SIZE = 100;

    private final StoredFileRepository storedFileRepository;
    private final ObjectStorageClient objectStorageClient;
    private final StorageProperties storageProperties;
    private final Clock clock;

    @Autowired
    public PendingUploadCleanupJob(
            StoredFileRepository storedFileRepository,
            ObjectStorageClient objectStorageClient,
            StorageProperties storageProperties
    ) {
        this(storedFileRepository, objectStorageClient, storageProperties, Clock.systemUTC());
    }

    PendingUploadCleanupJob(
            StoredFileRepository storedFileRepository,
            ObjectStorageClient objectStorageClient,
            StorageProperties storageProperties,
            Clock clock
    ) {
        this.storedFileRepository = storedFileRepository;
        this.objectStorageClient = objectStorageClient;
        this.storageProperties = storageProperties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.storage.cleanup.fixed-delay-ms:3600000}")
    @Transactional
    public int cleanupExpiredPendingUploads() {
        long expirationHours = storageProperties.getCleanup().getPendingExpirationHours();
        Instant now = Instant.now(clock);
        Instant cutoff = now.minus(expirationHours, ChronoUnit.HOURS);

        int totalCleaned = 0;
        while (true) {
            List<StoredFile> expiredBatch = storedFileRepository.findByStatusAndCreatedAtBefore(
                    FileStatus.PENDING_UPLOAD,
                    cutoff,
                    PageRequest.of(0, BATCH_SIZE)
            );
            if (expiredBatch.isEmpty()) {
                break;
            }

            for (StoredFile file : expiredBatch) {
                try {
                    objectStorageClient.deleteObject(file.getBucket(), file.getObjectKey());
                } catch (RuntimeException ex) {
                    log.warn(
                            "Failed to delete expired pending object '{}/{}' (fileId={}): {}",
                            file.getBucket(),
                            file.getObjectKey(),
                            file.getId(),
                            ex.getMessage()
                    );
                }
                file.setStatus(FileStatus.DELETED);
                file.setDeletedAt(now);
            }

            storedFileRepository.saveAll(expiredBatch);
            totalCleaned += expiredBatch.size();

            if (expiredBatch.size() < BATCH_SIZE) {
                break;
            }
        }

        if (totalCleaned > 0) {
            log.info("Cleaned up {} expired PENDING_UPLOAD file records older than {} hours",
                    totalCleaned, expirationHours);
        }
        return totalCleaned;
    }
}
