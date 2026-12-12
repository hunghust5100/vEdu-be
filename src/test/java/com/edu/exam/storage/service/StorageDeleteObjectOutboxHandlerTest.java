package com.edu.exam.storage.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.edu.exam.outbox.entity.OutboxEvent;
import com.edu.exam.outbox.entity.OutboxEventStatus;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.storage.provider.ObjectStorageClient;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StorageDeleteObjectOutboxHandlerTest {

    @Mock
    private ObjectStorageClient objectStorageClient;

    private StorageDeleteObjectOutboxHandler handler;

    @BeforeEach
    void setUp() {
        handler = new StorageDeleteObjectOutboxHandler(objectStorageClient);
    }

    @Test
    void handle_deletesObjectFromStorage() {
        OutboxEvent event = OutboxEvent.builder()
                .aggregateType("STORED_FILE")
                .aggregateId(UUID.randomUUID())
                .eventType(OutboxEventType.STORAGE_DELETE_OBJECT)
                .payload(Map.of(
                        "fileId", UUID.randomUUID().toString(),
                        "bucket", "exam-files",
                        "objectKey", "exam-documents/2026/12/test.pdf"
                ))
                .status(OutboxEventStatus.PROCESSING)
                .retryCount(0)
                .maxRetries(5)
                .nextRetryAt(Instant.now())
                .build();
        event.setId(UUID.randomUUID());

        assertThat(handler.supportedEventType()).isEqualTo(OutboxEventType.STORAGE_DELETE_OBJECT);
        handler.handle(event);

        verify(objectStorageClient).deleteObject("exam-files", "exam-documents/2026/12/test.pdf");
    }

    @Test
    void handle_skipsWhenBucketOrKeyMissing() {
        OutboxEvent event = OutboxEvent.builder()
                .aggregateType("STORED_FILE")
                .aggregateId(UUID.randomUUID())
                .eventType(OutboxEventType.STORAGE_DELETE_OBJECT)
                .payload(Map.of("bucket", "exam-files"))
                .status(OutboxEventStatus.PROCESSING)
                .retryCount(0)
                .maxRetries(5)
                .nextRetryAt(Instant.now())
                .build();
        event.setId(UUID.randomUUID());

        handler.handle(event);

        verify(objectStorageClient, never()).deleteObject(any(), any());
    }
}
