package com.edu.exam.storage.service;

import com.edu.exam.config.StorageProperties;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.service.OutboxService;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.StoredFile;
import com.edu.exam.storage.repository.StoredFileRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tác vụ định kỳ dọn dẹp các bản ghi {@code PENDING_UPLOAD} quá hạn theo từng batch transaction ngắn
 * và đẩy sự kiện {@code STORAGE_DELETE_OBJECT} vào Transactional Outbox để xóa an toàn trên Object Storage.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.storage.cleanup.enabled", havingValue = "true", matchIfMissing = true)
public class PendingUploadCleanupJob {

    private static final int BATCH_SIZE = 100;

    private final StoredFileRepository storedFileRepository;
    private final OutboxService outboxService;
    private final StorageProperties storageProperties;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Autowired
    public PendingUploadCleanupJob(
            StoredFileRepository storedFileRepository,
            OutboxService outboxService,
            StorageProperties storageProperties,
            TransactionTemplate transactionTemplate
    ) {
        this(storedFileRepository, outboxService, storageProperties, transactionTemplate, Clock.systemUTC());
    }

    PendingUploadCleanupJob(
            StoredFileRepository storedFileRepository,
            OutboxService outboxService,
            StorageProperties storageProperties,
            TransactionTemplate transactionTemplate,
            Clock clock
    ) {
        this.storedFileRepository = storedFileRepository;
        this.outboxService = outboxService;
        this.storageProperties = storageProperties;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.storage.cleanup.fixed-delay-ms:3600000}")
    public int cleanupExpiredPendingUploads() {
        long expirationHours = storageProperties.getCleanup().getPendingExpirationHours();
        Instant now = Instant.now(clock);
        Instant cutoff = now.minus(expirationHours, ChronoUnit.HOURS);

        int totalCleaned = 0;
        while (true) {
            Integer cleanedInBatch = transactionTemplate.execute(status -> {
                List<StoredFile> expiredBatch = storedFileRepository.findByStatusAndCreatedAtBefore(
                        FileStatus.PENDING_UPLOAD,
                        cutoff,
                        PageRequest.of(0, BATCH_SIZE)
                );
                if (expiredBatch.isEmpty()) {
                    return 0;
                }

                for (StoredFile file : expiredBatch) {
                    file.setStatus(FileStatus.DELETED);
                    file.setDeletedAt(now);
                }
                storedFileRepository.saveAll(expiredBatch);

                for (StoredFile file : expiredBatch) {
                    outboxService.publish(
                            "STORED_FILE",
                            file.getId(),
                            OutboxEventType.STORAGE_DELETE_OBJECT,
                            Map.of(
                                    "fileId", file.getId().toString(),
                                    "bucket", file.getBucket(),
                                    "objectKey", file.getObjectKey()
                            )
                    );
                }
                return expiredBatch.size();
            });

            int count = cleanedInBatch != null ? cleanedInBatch : 0;
            if (count == 0) {
                break;
            }
            totalCleaned += count;
            if (count < BATCH_SIZE) {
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
