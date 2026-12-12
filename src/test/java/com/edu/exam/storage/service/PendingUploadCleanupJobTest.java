package com.edu.exam.storage.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.config.StorageProperties;
import com.edu.exam.storage.entity.FileCategory;
import com.edu.exam.storage.entity.FileStatus;
import com.edu.exam.storage.entity.StoredFile;
import com.edu.exam.storage.provider.ObjectStorageClient;
import com.edu.exam.storage.repository.StoredFileRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PendingUploadCleanupJobTest {

    @Mock
    private StoredFileRepository storedFileRepository;

    @Mock
    private ObjectStorageClient objectStorageClient;

    @Test
    void cleanupExpiredPendingUploads_deletesFromStorageAndMarksRecordsDeleted() {
        Instant fixedNow = Instant.parse("2026-12-12T12:00:00Z");
        Clock fixedClock = Clock.fixed(fixedNow, ZoneOffset.UTC);

        StorageProperties properties = new StorageProperties();
        properties.getCleanup().setPendingExpirationHours(24);

        PendingUploadCleanupJob job = new PendingUploadCleanupJob(
                storedFileRepository,
                objectStorageClient,
                properties,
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

        doThrow(new RuntimeException("transient S3 error"))
                .when(objectStorageClient).deleteObject("exam-files", expired1.getObjectKey());

        int cleaned = job.cleanupExpiredPendingUploads();

        assertThat(cleaned).isEqualTo(2);
        assertThat(expired1.getStatus()).isEqualTo(FileStatus.DELETED);
        assertThat(expired1.getDeletedAt()).isEqualTo(fixedNow);
        assertThat(expired2.getStatus()).isEqualTo(FileStatus.DELETED);
        assertThat(expired2.getDeletedAt()).isEqualTo(fixedNow);
        verify(objectStorageClient).deleteObject("exam-files", expired1.getObjectKey());
        verify(objectStorageClient).deleteObject("exam-files", expired2.getObjectKey());
        verify(storedFileRepository).saveAll(List.of(expired1, expired2));
    }
}
