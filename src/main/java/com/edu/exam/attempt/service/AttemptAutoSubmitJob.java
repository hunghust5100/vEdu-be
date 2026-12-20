package com.edu.exam.attempt.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Tác vụ nền định kỳ tự động thu bài và chấm điểm các lượt thi {@code IN_PROGRESS} đã hết giờ
 * (sử dụng {@code FOR UPDATE SKIP LOCKED}, an toàn khi chạy đa instance).
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.attempt.auto-submit.enabled", havingValue = "true", matchIfMissing = true)
public class AttemptAutoSubmitJob {

    private final AttemptService attemptService;

    @Value("${app.attempt.auto-submit.batch-size:50}")
    private int batchSize;

    @Scheduled(fixedDelayString = "${app.attempt.auto-submit.poll-interval-ms:15000}")
    public void autoSubmitExpired() {
        int count = attemptService.autoSubmitExpiredAttempts(batchSize);
        if (count > 0) {
            log.info("Auto-submitted {} expired exam attempt(s)", count);
        }
    }
}
