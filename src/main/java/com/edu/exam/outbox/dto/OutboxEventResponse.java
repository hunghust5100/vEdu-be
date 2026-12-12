package com.edu.exam.outbox.dto;

import com.edu.exam.outbox.entity.OutboxEventStatus;
import com.edu.exam.outbox.entity.OutboxEventType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * DTO phản hồi chi tiết một bản ghi sự kiện trong bảng Transactional Outbox.
 */
public record OutboxEventResponse(
        UUID id,
        String aggregateType,
        UUID aggregateId,
        OutboxEventType eventType,
        Map<String, Object> payload,
        OutboxEventStatus status,
        int retryCount,
        int maxRetries,
        Instant nextRetryAt,
        Instant lockedAt,
        Instant processedAt,
        String lastError,
        Instant createdAt,
        Instant updatedAt
) {
}
