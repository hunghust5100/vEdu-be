package com.edu.exam.outbox.service;

import com.edu.exam.config.OutboxProperties;
import com.edu.exam.outbox.entity.OutboxEvent;
import com.edu.exam.outbox.entity.OutboxEventStatus;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.repository.OutboxEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Bộ điều phối Relay Transactional Outbox theo mô hình 3 bước tách transaction:
 * (1) Claim ngắn hạn bằng {@code FOR UPDATE SKIP LOCKED}, (2) Thực thi handler NGOÀI transaction DB,
 * (3) Chốt trạng thái {@code PROCESSED} / lập lịch exponential backoff / {@code DEAD}.
 */
@Slf4j
@Service
public class OutboxRelayService {

    private static final int MAX_ERROR_LENGTH = 2000;

    private final OutboxEventRepository outboxEventRepository;
    private final OutboxProperties outboxProperties;
    private final TransactionTemplate transactionTemplate;
    private final Map<OutboxEventType, OutboxEventHandler> handlersByType;
    private final Clock clock;

    @Autowired
    public OutboxRelayService(
            OutboxEventRepository outboxEventRepository,
            OutboxProperties outboxProperties,
            TransactionTemplate transactionTemplate,
            List<OutboxEventHandler> handlers
    ) {
        this(outboxEventRepository, outboxProperties, transactionTemplate, handlers, Clock.systemUTC());
    }

    OutboxRelayService(
            OutboxEventRepository outboxEventRepository,
            OutboxProperties outboxProperties,
            TransactionTemplate transactionTemplate,
            List<OutboxEventHandler> handlers,
            Clock clock
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.outboxProperties = outboxProperties;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
        this.handlersByType = new EnumMap<>(OutboxEventType.class);
        for (OutboxEventHandler handler : handlers) {
            this.handlersByType.put(handler.supportedEventType(), handler);
        }
    }

    /**
     * Phục hồi lock bị treo (nếu instance crash lúc đang PROCESSING), claim một lô event đến hạn và thực thi.
     */
    public int relayDueEvents() {
        recoverStaleLocks();

        List<OutboxEvent> claimed = claimBatch();
        if (claimed == null || claimed.isEmpty()) {
            return 0;
        }

        int processedCount = 0;
        for (OutboxEvent event : claimed) {
            OutboxEventHandler handler = handlersByType.get(event.getEventType());
            if (handler == null) {
                markDeadImmediately(event.getId(), "No OutboxEventHandler registered for " + event.getEventType());
                continue;
            }

            try {
                // Thực thi gọi mạng / MinIO hoàn toàn NGOÀI transaction DB!
                handler.handle(event);
                markProcessed(event.getId());
                processedCount++;
            } catch (NonRetryableOutboxException ex) {
                String reason = truncateError(
                        ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName()
                );
                log.error(
                        "Outbox event {} ({}) failed with non-retryable error; moving straight to DEAD: {}",
                        event.getId(),
                        event.getEventType(),
                        reason
                );
                markDeadImmediately(event.getId(), reason);
                notifyDeadLetterSafely(handler, event, reason);
            } catch (RuntimeException ex) {
                log.warn(
                        "Outbox event {} ({}, attempt {}/{}) failed: {}",
                        event.getId(),
                        event.getEventType(),
                        event.getRetryCount() + 1,
                        event.getMaxRetries(),
                        ex.getMessage()
                );
                String reason = truncateError(
                        ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName()
                );
                boolean movedToDead = scheduleRetryOrMarkDead(event.getId(), reason);
                if (movedToDead) {
                    notifyDeadLetterSafely(handler, event, reason);
                }
            }
        }
        return processedCount;
    }

    public int recoverStaleLocks() {
        Instant cutoff = Instant.now(clock).minusSeconds(outboxProperties.getStaleLockTimeoutSeconds());
        List<OutboxEvent> deadEvents = new ArrayList<>();
        Integer recovered = transactionTemplate.execute(status -> {
            List<OutboxEvent> stale = outboxEventRepository.findStaleProcessingForUpdate(
                    cutoff,
                    outboxProperties.getBatchSize()
            );
            if (stale.isEmpty()) {
                return 0;
            }
            Instant now = Instant.now(clock);
            for (OutboxEvent event : stale) {
                int nextRetryCount = event.getRetryCount() + 1;
                event.setRetryCount(nextRetryCount);
                event.setLockedAt(null);
                event.setLastError("Recovered stale PROCESSING lock after timeout");
                if (nextRetryCount >= event.getMaxRetries()) {
                    event.setStatus(OutboxEventStatus.DEAD);
                    deadEvents.add(event);
                } else {
                    event.setStatus(OutboxEventStatus.PENDING);
                    event.setNextRetryAt(now);
                }
            }
            outboxEventRepository.saveAll(stale);
            log.warn("Recovered {} stale PROCESSING outbox events", stale.size());
            return stale.size();
        });
        for (OutboxEvent dead : deadEvents) {
            notifyDeadLetterSafely(handlersByType.get(dead.getEventType()), dead, dead.getLastError());
        }
        return recovered != null ? recovered : 0;
    }

    public int purgeOldProcessedEvents() {
        Instant cutoff = Instant.now(clock).minus(outboxProperties.getProcessedRetentionDays(), ChronoUnit.DAYS);
        Integer deleted = transactionTemplate.execute(status ->
                outboxEventRepository.deleteByStatusAndProcessedAtBefore(OutboxEventStatus.PROCESSED, cutoff)
        );
        int count = deleted != null ? deleted : 0;
        if (count > 0) {
            log.info("Purged {} processed outbox events older than {} days",
                    count, outboxProperties.getProcessedRetentionDays());
        }
        return count;
    }

    private List<OutboxEvent> claimBatch() {
        return transactionTemplate.execute(status -> {
            Instant now = Instant.now(clock);
            List<OutboxEvent> due = outboxEventRepository.findDuePendingForUpdate(
                    now,
                    outboxProperties.getBatchSize()
            );
            if (due.isEmpty()) {
                return List.of();
            }
            for (OutboxEvent event : due) {
                event.setStatus(OutboxEventStatus.PROCESSING);
                event.setLockedAt(now);
            }
            return outboxEventRepository.saveAll(due);
        });
    }

    private void markProcessed(UUID eventId) {
        transactionTemplate.executeWithoutResult(status -> outboxEventRepository.findById(eventId).ifPresent(event -> {
            event.setStatus(OutboxEventStatus.PROCESSED);
            event.setProcessedAt(Instant.now(clock));
            event.setLockedAt(null);
            event.setLastError(null);
            outboxEventRepository.save(event);
        }));
    }

    private void markDeadImmediately(UUID eventId, String reason) {
        transactionTemplate.executeWithoutResult(status -> outboxEventRepository.findById(eventId).ifPresent(event -> {
            event.setStatus(OutboxEventStatus.DEAD);
            event.setLockedAt(null);
            event.setLastError(truncateError(reason));
            outboxEventRepository.save(event);
        }));
    }

    private boolean scheduleRetryOrMarkDead(UUID eventId, String reason) {
        Boolean movedToDead = transactionTemplate.execute(status -> outboxEventRepository.findById(eventId)
                .map(event -> {
                    int nextRetryCount = event.getRetryCount() + 1;
                    event.setRetryCount(nextRetryCount);
                    event.setLockedAt(null);
                    event.setLastError(reason);

                    boolean dead = nextRetryCount >= event.getMaxRetries();
                    if (dead) {
                        event.setStatus(OutboxEventStatus.DEAD);
                        log.error("Outbox event {} ({}) exhausted {} retries and moved to DEAD",
                                event.getId(), event.getEventType(), event.getMaxRetries());
                    } else {
                        long delaySeconds = computeBackoffSeconds(nextRetryCount);
                        event.setStatus(OutboxEventStatus.PENDING);
                        event.setNextRetryAt(Instant.now(clock).plusSeconds(delaySeconds));
                    }
                    outboxEventRepository.save(event);
                    return dead;
                })
                .orElse(false));
        return Boolean.TRUE.equals(movedToDead);
    }

    private void notifyDeadLetterSafely(OutboxEventHandler handler, OutboxEvent event, String reason) {
        if (handler == null) {
            return;
        }
        try {
            handler.onDeadLetter(event, reason);
        } catch (RuntimeException callbackEx) {
            log.warn("onDeadLetter callback failed for outbox event {} ({}): {}",
                    event.getId(), event.getEventType(), callbackEx.getMessage());
        }
    }

    long computeBackoffSeconds(int attemptNumber) {
        long base = outboxProperties.getRetryBaseDelaySeconds();
        long max = outboxProperties.getRetryMaxDelaySeconds();
        int shift = Math.min(Math.max(attemptNumber - 1, 0), 20);
        long delay = base * (1L << shift);
        return Math.min(delay, max);
    }

    private String truncateError(String error) {
        if (error == null) {
            return null;
        }
        return error.length() > MAX_ERROR_LENGTH ? error.substring(0, MAX_ERROR_LENGTH) : error;
    }
}
