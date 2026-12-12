package com.edu.exam.outbox.service;

import com.edu.exam.common.response.PageResponse;
import com.edu.exam.config.OutboxProperties;
import com.edu.exam.exception.AppException;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.outbox.dto.OutboxEventResponse;
import com.edu.exam.outbox.dto.OutboxStatsResponse;
import com.edu.exam.outbox.entity.OutboxEvent;
import com.edu.exam.outbox.entity.OutboxEventStatus;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.repository.OutboxEventRepository;
import com.edu.exam.outbox.repository.OutboxEventSpecification;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dịch vụ ghi sự kiện Outbox trong cùng transaction nghiệp vụ và cung cấp thao tác quản trị (tra cứu, thống kê, retry).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final OutboxProperties outboxProperties;

    /**
     * Ghi sự kiện vào bảng {@code outbox_events} tham gia cùng transaction hiện tại của nghiệp vụ gọi.
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public OutboxEvent publish(
            String aggregateType,
            UUID aggregateId,
            OutboxEventType eventType,
            Map<String, Object> payload
    ) {
        OutboxEvent event = OutboxEvent.builder()
                .aggregateType(aggregateType)
                .aggregateId(aggregateId)
                .eventType(eventType)
                .payload(payload != null ? new LinkedHashMap<>(payload) : Map.of())
                .status(OutboxEventStatus.PENDING)
                .retryCount(0)
                .maxRetries(outboxProperties.getDefaultMaxRetries())
                .nextRetryAt(Instant.now())
                .build();
        return outboxEventRepository.save(event);
    }

    public PageResponse<OutboxEventResponse> searchEvents(
            OutboxEventStatus status,
            OutboxEventType eventType,
            String aggregateType,
            UUID aggregateId,
            Pageable pageable
    ) {
        Page<OutboxEvent> page = outboxEventRepository.findAll(
                OutboxEventSpecification.withFilters(status, eventType, aggregateType, aggregateId),
                pageable
        );
        return PageResponse.from(page, this::toResponse);
    }

    public OutboxStatsResponse getStats() {
        return new OutboxStatsResponse(
                outboxEventRepository.countByStatus(OutboxEventStatus.PENDING),
                outboxEventRepository.countByStatus(OutboxEventStatus.PROCESSING),
                outboxEventRepository.countByStatus(OutboxEventStatus.PROCESSED),
                outboxEventRepository.countByStatus(OutboxEventStatus.DEAD)
        );
    }

    @Transactional
    public OutboxEventResponse retryDeadEvent(UUID eventId) {
        OutboxEvent event = outboxEventRepository.findById(eventId)
                .orElseThrow(() -> new AppException(ErrorCode.OUTBOX_EVENT_NOT_FOUND));
        if (event.getStatus() != OutboxEventStatus.DEAD && event.getStatus() != OutboxEventStatus.PENDING) {
            throw new AppException(
                    ErrorCode.OUTBOX_EVENT_INVALID_STATE,
                    "Only DEAD or PENDING outbox events can be manually retried (current: " + event.getStatus() + ")"
            );
        }

        Map<String, Object> updatedPayload = event.getPayload() != null
                ? new LinkedHashMap<>(event.getPayload())
                : new LinkedHashMap<>();
        updatedPayload.put("_manualRetry", true);
        event.setPayload(updatedPayload);
        event.setStatus(OutboxEventStatus.PENDING);
        event.setRetryCount(0);
        event.setNextRetryAt(Instant.now());
        event.setLockedAt(null);
        event.setLastError(null);
        return toResponse(outboxEventRepository.save(event));
    }

    public OutboxEventResponse toResponse(OutboxEvent event) {
        return new OutboxEventResponse(
                event.getId(),
                event.getAggregateType(),
                event.getAggregateId(),
                event.getEventType(),
                event.getPayload(),
                event.getStatus(),
                event.getRetryCount(),
                event.getMaxRetries(),
                event.getNextRetryAt(),
                event.getLockedAt(),
                event.getProcessedAt(),
                event.getLastError(),
                event.getCreatedAt(),
                event.getUpdatedAt()
        );
    }
}
