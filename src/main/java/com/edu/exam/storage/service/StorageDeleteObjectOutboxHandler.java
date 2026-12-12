package com.edu.exam.storage.service;

import com.edu.exam.outbox.entity.OutboxEvent;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.service.OutboxEventHandler;
import com.edu.exam.storage.provider.ObjectStorageClient;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Outbox handler thực hiện xóa vật lý đối tượng trên Object Storage (MinIO/S3)
 * sau khi giao dịch đánh dấu {@code DELETED} trong PostgreSQL đã commit thành công.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StorageDeleteObjectOutboxHandler implements OutboxEventHandler {

    private final ObjectStorageClient objectStorageClient;

    @Override
    public OutboxEventType supportedEventType() {
        return OutboxEventType.STORAGE_DELETE_OBJECT;
    }

    @Override
    public void handle(OutboxEvent event) {
        Map<String, Object> payload = event.getPayload();
        String bucket = payload != null && payload.get("bucket") != null
                ? String.valueOf(payload.get("bucket")).trim()
                : "";
        String objectKey = payload != null && payload.get("objectKey") != null
                ? String.valueOf(payload.get("objectKey")).trim()
                : "";

        if (bucket.isBlank() || objectKey.isBlank()) {
            log.warn("Skipping STORAGE_DELETE_OBJECT outbox event {} due to missing bucket/objectKey", event.getId());
            return;
        }

        objectStorageClient.deleteObject(bucket, objectKey);
        log.debug("Deleted object '{}/{}' via outbox event {}", bucket, objectKey, event.getId());
    }
}
