package com.edu.exam.outbox.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tác vụ lập lịch định kỳ chạy {@link OutboxRelayService} để gửi các sự kiện Outbox và dọn bản ghi cũ.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelayJob {

    private final OutboxRelayService outboxRelayService;

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void pollAndRelay() {
        outboxRelayService.relayDueEvents();
    }

    @Scheduled(fixedDelay = 86_400_000L, initialDelay = 60_000L)
    public void purgeOldProcessedEvents() {
        outboxRelayService.purgeOldProcessedEvents();
    }
}
