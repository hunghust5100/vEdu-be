package com.edu.exam.storage.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.config.StorageProperties;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.service.OutboxService;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.StoredFile;
import com.edu.exam.storage.repository.StoredFileRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class PendingUploadCleanupJobTest {

    @Mock
    private StoredFileRepository storedFileRepository;

    @Mock
    private OutboxService outboxService;

    @Test
    void cleanupExpiredPendingUploads_marksRecordsDeletedAndPublishesOutboxEvents() {
        Instant fixedNow = Instant.parse("2026-12-12T12:00:00Z");
        Clock fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC);

        StorageProperties properties = new StorageProperties();
        properties.getCleanup().setPendingExpirationHours(24);

        TransactionTemplate immediateTx = new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(new SimpleTransactionStatus());
            }
        };

        PendingUploadCleanupJob job = new PendingUploadCleanupJob(
                storedFileRepository,
                outboxService,
                properties,
                immediateTx,
                fixedClock
        );

        StoredFile expired1 = StoredFile.builder()
                .bucket("exam-files")
                .objectKey("exam-documents/2026/12/old-1.pdf")
                .category(FileCategory.EXAM_DOCUMENT)
                .status(FileStatus.PENDING_UPLOAD)
                .ownerId(UUID.randomUUID())
                .build();
        expired1.setId(UUID.randomUUID());

        StoredFile expired2 = StoredFile.builder()
                .bucket("exam-files")
                .objectKey("exam-documents/2026/12/old-2.pdf")
                .category(FileCategory.EXAM_DOCUMENT)
                .status(FileStatus.PENDING_UPLOAD)
                .ownerId(UUID.randomUUID())
                .build();
        expired2.setId(UUID.randomUUID());

        when(storedFileRepository.findByStatusAndCreatedAtBefore(
                eq(FileStatus.PENDING_UPLOAD),
                eq(Instant.parse("2026-12-11T12:00:00Z")),
                any()
        )).thenReturn(List.of(expired1, expired2));

        int cleaned = job.cleanupExpiredPendingUploads();

        assertThat(cleaned).isEqualTo(2);
        assertThat(expired1.getStatus()).isEqualTo(FileStatus.DELETED);
        assertThat(expired1.getDeletedAt()).isEqualTo(fixedNow);
        assertThat(expired2.getStatus()).isEqualTo(FileStatus.DELETED);
        assertThat(expired2.getDeletedAt()).isEqualTo(fixedNow);
        verify(storedFileRepository).saveAll(List.of(expired1, expired2));
        verify(outboxService).publish(
                eq("STORED_FILE"),
                eq(expired1.getId()),
                eq(OutboxEventType.STORAGE_DELETE_OBJECT),
                eq(Map.of(
                        "fileId", expired1.getId().toString(),
                        "bucket", "exam-files",
                        "objectKey", expired1.getObjectKey()
                ))
        );
        verify(outboxService).publish(
                eq("STORED_FILE"),
                eq(expired2.getId()),
                eq(OutboxEventType.STORAGE_DELETE_OBJECT),
                eq(Map.of(
                        "fileId", expired2.getId().toString(),
                        "bucket", "exam-files",
                        "objectKey", expired2.getObjectKey()
                ))
        );
    }
}
