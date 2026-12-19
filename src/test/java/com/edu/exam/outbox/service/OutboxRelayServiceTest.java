package com.edu.exam.outbox.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.config.OutboxProperties;
import com.edu.exam.outbox.entity.OutboxEvent;
import com.edu.exam.outbox.entity.OutboxEventStatus;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.repository.OutboxEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class OutboxRelayServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-12T10:00:00Z");

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private OutboxEventHandler ocrHandler;

    private OutboxProperties properties;
    private OutboxRelayService relayService;

    @BeforeEach
    void setUp() {
        properties = new OutboxProperties();
        properties.setBatchSize(10);
        properties.setDefaultMaxRetries(3);
        properties.setRetryBaseDelaySeconds(5);
        properties.setRetryMaxDelaySeconds(300);
        properties.setStaleLockTimeoutSeconds(120);

        when(ocrHandler.supportedEventType()).thenReturn(OutboxEventType.OCR_JOB_DISPATCH);

        TransactionTemplate immediateTx = new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(new SimpleTransactionStatus());
            }
        };

        relayService = new OutboxRelayService(
                outboxEventRepository,
                properties,
                immediateTx,
                List.of(ocrHandler),
                Clock.fixed(FIXED_NOW, ZoneOffset.UTC)
        );
    }

    @Test
    void relayDueEvents_marksEventProcessedWhenHandlerSucceeds() {
        OutboxEvent event = buildEvent(OutboxEventType.OCR_JOB_DISPATCH, 0, 3);
        when(outboxEventRepository.findStaleProcessingForUpdate(any(), anyInt())).thenReturn(List.of());
        when(outboxEventRepository.findDuePendingForUpdate(any(), anyInt())).thenReturn(List.of(event));
        when(outboxEventRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(outboxEventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(outboxEventRepository.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));

        int processed = relayService.relayDueEvents();

        assertThat(processed).isEqualTo(1);
        verify(ocrHandler).handle(event);
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.PROCESSED);
        assertThat(event.getProcessedAt()).isEqualTo(FIXED_NOW);
        assertThat(event.getLockedAt()).isNull();
        assertThat(event.getLastError()).isNull();
    }

    @Test
    void relayDueEvents_schedulesExponentialBackoffWhenHandlerFailsBeforeMaxRetries() {
        OutboxEvent event = buildEvent(OutboxEventType.OCR_JOB_DISPATCH, 1, 3);
        when(outboxEventRepository.findStaleProcessingForUpdate(any(), anyInt())).thenReturn(List.of());
        when(outboxEventRepository.findDuePendingForUpdate(any(), anyInt())).thenReturn(List.of(event));
        when(outboxEventRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(outboxEventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(outboxEventRepository.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new RuntimeException("AI service timeout")).when(ocrHandler).handle(event);

        int processed = relayService.relayDueEvents();

        assertThat(processed).isZero();
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(event.getRetryCount()).isEqualTo(2);
        // attempt #2 => base(5) * 2^(2-1) = 10s
        assertThat(event.getNextRetryAt()).isEqualTo(FIXED_NOW.plusSeconds(10));
        assertThat(event.getLockedAt()).isNull();
        assertThat(event.getLastError()).contains("AI service timeout");
    }

    @Test
    void relayDueEvents_movesEventToDeadWhenRetriesExhausted() {
        OutboxEvent event = buildEvent(OutboxEventType.OCR_JOB_DISPATCH, 2, 3);
        when(outboxEventRepository.findStaleProcessingForUpdate(any(), anyInt())).thenReturn(List.of());
        when(outboxEventRepository.findDuePendingForUpdate(any(), anyInt())).thenReturn(List.of(event));
        when(outboxEventRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(outboxEventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(outboxEventRepository.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new RuntimeException("Connection refused")).when(ocrHandler).handle(event);

        int processed = relayService.relayDueEvents();

        assertThat(processed).isZero();
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.DEAD);
        assertThat(event.getRetryCount()).isEqualTo(3);
        assertThat(event.getLockedAt()).isNull();
        assertThat(event.getLastError()).contains("Connection refused");
        verify(ocrHandler).onDeadLetter(event, "Connection refused");
    }

    @Test
    void relayDueEvents_movesNonRetryableFailureStraightToDeadAndCallsHook() {
        OutboxEvent event = buildEvent(OutboxEventType.OCR_JOB_DISPATCH, 0, 3);
        when(outboxEventRepository.findStaleProcessingForUpdate(any(), anyInt())).thenReturn(List.of());
        when(outboxEventRepository.findDuePendingForUpdate(any(), anyInt())).thenReturn(List.of(event));
        when(outboxEventRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
        when(outboxEventRepository.findById(event.getId())).thenReturn(Optional.of(event));
        when(outboxEventRepository.save(any(OutboxEvent.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new NonRetryableOutboxException("HTTP 403 internal preset")).when(ocrHandler).handle(event);

        int processed = relayService.relayDueEvents();

        assertThat(processed).isZero();
        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.DEAD);
        assertThat(event.getRetryCount()).isZero();
        assertThat(event.getLastError()).contains("HTTP 403 internal preset");
        verify(ocrHandler).onDeadLetter(event, "HTTP 403 internal preset");
    }

    @Test
    void recoverStaleLocks_returnsStuckProcessingEventToPendingOrDead() {
        OutboxEvent recoverable = buildEvent(OutboxEventType.OCR_JOB_DISPATCH, 0, 3);
        recoverable.setStatus(OutboxEventStatus.PROCESSING);
        recoverable.setLockedAt(FIXED_NOW.minusSeconds(600));

        OutboxEvent exhausted = buildEvent(OutboxEventType.OCR_JOB_DISPATCH, 2, 3);
        exhausted.setStatus(OutboxEventStatus.PROCESSING);
        exhausted.setLockedAt(FIXED_NOW.minusSeconds(600));

        when(outboxEventRepository.findStaleProcessingForUpdate(
                FIXED_NOW.minusSeconds(120),
                10
        )).thenReturn(List.of(recoverable, exhausted));

        int recovered = relayService.recoverStaleLocks();

        assertThat(recovered).isEqualTo(2);
        assertThat(recoverable.getStatus()).isEqualTo(OutboxEventStatus.PENDING);
        assertThat(recoverable.getRetryCount()).isEqualTo(1);
        assertThat(recoverable.getLockedAt()).isNull();

        assertThat(exhausted.getStatus()).isEqualTo(OutboxEventStatus.DEAD);
        assertThat(exhausted.getRetryCount()).isEqualTo(3);
        assertThat(exhausted.getLockedAt()).isNull();
    }

    private OutboxEvent buildEvent(OutboxEventType type, int retryCount, int maxRetries) {
        OutboxEvent event = OutboxEvent.builder()
                .aggregateType("OCR_JOB")
                .aggregateId(UUID.randomUUID())
                .eventType(type)
                .payload(Map.of("k", "v"))
                .status(OutboxEventStatus.PENDING)
                .retryCount(retryCount)
                .maxRetries(maxRetries)
                .nextRetryAt(FIXED_NOW)
                .build();
        event.setId(UUID.randomUUID());
        return event;
    }
}
