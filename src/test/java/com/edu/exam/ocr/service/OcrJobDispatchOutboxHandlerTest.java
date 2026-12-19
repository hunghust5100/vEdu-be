package com.edu.exam.ocr.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.edu.exam.config.AiServiceProperties;
import com.edu.exam.exception.ErrorCode;
import com.edu.exam.ocr.client.AiServiceClient;
import com.edu.exam.ocr.client.AiServiceNonRetryableException;
import com.edu.exam.ocr.client.dto.AiServiceJobResponse;
import com.edu.exam.ocr.client.dto.AiServiceRunRequest;
import com.edu.exam.ocr.entity.OcrJob;
import com.edu.exam.ocr.entity.OcrJobStatus;
import com.edu.exam.ocr.repository.OcrJobRepository;
import com.edu.exam.outbox.entity.OutboxEvent;
import com.edu.exam.outbox.entity.OutboxEventStatus;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.service.NonRetryableOutboxException;
import com.edu.exam.storage.service.FileStorageService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class OcrJobDispatchOutboxHandlerTest {

    @Mock
    private OcrJobRepository ocrJobRepository;

    @Mock
    private AiServiceClient aiServiceClient;

    @Mock
    private FileStorageService fileStorageService;

    private OcrJobDispatchOutboxHandler handler;

    @BeforeEach
    void setUp() {
        AiServiceProperties properties = new AiServiceProperties();
        properties.setPresignedFileTtlSeconds(3600);

        TransactionTemplate immediateTx = new TransactionTemplate() {
            @Override
            public <T> T execute(TransactionCallback<T> action) {
                return action.doInTransaction(new SimpleTransactionStatus());
            }
        };

        handler = new OcrJobDispatchOutboxHandler(
                ocrJobRepository,
                aiServiceClient,
                fileStorageService,
                properties,
                immediateTx
        );
    }

    @Test
    void handle_firstAttemptGeneratesFreshPresignedUrlAndEnqueuesCleanRequest() {
        UUID ocrJobId = UUID.randomUUID();
        UUID sourceFileId = UUID.randomUUID();
        UUID aiJobId = UUID.randomUUID();

        OcrJob job = OcrJob.builder()
                .sourceFileId(sourceFileId)
                .sourceFilename("DeToan.pdf")
                .serviceCode("ocr")
                .status(OcrJobStatus.QUEUED)
                .ownerId(UUID.randomUUID())
                .build();
        job.setId(ocrJobId);

        OutboxEvent event = OutboxEvent.builder()
                .aggregateType("OCR_JOB")
                .aggregateId(ocrJobId)
                .eventType(OutboxEventType.OCR_JOB_DISPATCH)
                .payload(Map.of("configCode", "standard"))
                .status(OutboxEventStatus.PROCESSING)
                .retryCount(0)
                .maxRetries(5)
                .nextRetryAt(Instant.now())
                .build();
        event.setId(UUID.randomUUID());

        when(ocrJobRepository.findByIdAndDeletedAtIsNull(ocrJobId)).thenReturn(Optional.of(job));
        when(fileStorageService.generateInternalDownloadUrl(eq(sourceFileId), any()))
                .thenReturn("http://host.docker.internal:9000/exam-files/DeToan.pdf?sig=fresh");
        when(aiServiceClient.enqueueOcrJob(any(AiServiceRunRequest.class))).thenReturn(new AiServiceJobResponse(
                aiJobId, ocrJobId.toString(), "ocr", "llm", "gemini-2.5-flash", "queued",
                null, 0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO, Map.of(), null, null, "pending",
                Instant.now(), null, null
        ));
        when(ocrJobRepository.save(any(OcrJob.class))).thenAnswer(inv -> inv.getArgument(0));

        handler.handle(event);

        verify(aiServiceClient, never()).findJobByExternalId(any(), any());
        ArgumentCaptor<AiServiceRunRequest> reqCaptor = ArgumentCaptor.forClass(AiServiceRunRequest.class);
        verify(aiServiceClient).enqueueOcrJob(reqCaptor.capture());
        assertThat(reqCaptor.getValue().configCode()).isEqualTo("standard");
        assertThat(reqCaptor.getValue().input())
                .containsOnlyKeys("file_url", "filename");
        assertThat(job.getAiJobId()).isEqualTo(aiJobId);
        assertThat(job.getPipelineType()).isEqualTo("llm");
    }

    @Test
    void handle_retryAdoptsExistingRemoteJobWithoutDuplicateEnqueue() {
        UUID ocrJobId = UUID.randomUUID();
        UUID sourceFileId = UUID.randomUUID();
        UUID existingAiJobId = UUID.randomUUID();

        OcrJob job = OcrJob.builder()
                .sourceFileId(sourceFileId)
                .sourceFilename("DeToan.pdf")
                .serviceCode("ocr")
                .status(OcrJobStatus.QUEUED)
                .ownerId(UUID.randomUUID())
                .build();
        job.setId(ocrJobId);

        OutboxEvent retryEvent = OutboxEvent.builder()
                .aggregateType("OCR_JOB")
                .aggregateId(ocrJobId)
                .eventType(OutboxEventType.OCR_JOB_DISPATCH)
                .payload(Map.of("configCode", "standard"))
                .status(OutboxEventStatus.PROCESSING)
                .retryCount(1)
                .maxRetries(5)
                .nextRetryAt(Instant.now())
                .build();
        retryEvent.setId(UUID.randomUUID());

        when(ocrJobRepository.findByIdAndDeletedAtIsNull(ocrJobId)).thenReturn(Optional.of(job));
        when(aiServiceClient.findJobByExternalId("ocr", ocrJobId.toString())).thenReturn(Optional.of(
                new AiServiceJobResponse(
                        existingAiJobId, ocrJobId.toString(), "ocr", "llm", "gemini-2.5-flash", "running",
                        null, 0, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO, Map.of(), null, null, "pending",
                        Instant.now(), Instant.now(), null
                )
        ));
        when(ocrJobRepository.save(any(OcrJob.class))).thenAnswer(inv -> inv.getArgument(0));

        handler.handle(retryEvent);

        verify(aiServiceClient).findJobByExternalId("ocr", ocrJobId.toString());
        verify(aiServiceClient, never()).enqueueOcrJob(any());
        assertThat(job.getAiJobId()).isEqualTo(existingAiJobId);
        assertThat(job.getStatus()).isEqualTo(OcrJobStatus.RUNNING);
    }

    @Test
    void handle_wrapsAiServiceNonRetryableExceptionIntoNonRetryableOutboxException() {
        UUID ocrJobId = UUID.randomUUID();
        UUID sourceFileId = UUID.randomUUID();
        OcrJob job = OcrJob.builder()
                .sourceFileId(sourceFileId)
                .sourceFilename("DeToan.pdf")
                .serviceCode("ocr")
                .status(OcrJobStatus.QUEUED)
                .ownerId(UUID.randomUUID())
                .build();
        job.setId(ocrJobId);

        OutboxEvent event = OutboxEvent.builder()
                .aggregateType("OCR_JOB")
                .aggregateId(ocrJobId)
                .eventType(OutboxEventType.OCR_JOB_DISPATCH)
                .payload(Map.of("configCode", "internal_only"))
                .status(OutboxEventStatus.PROCESSING)
                .retryCount(0)
                .maxRetries(5)
                .nextRetryAt(Instant.now())
                .build();
        event.setId(UUID.randomUUID());

        when(ocrJobRepository.findByIdAndDeletedAtIsNull(ocrJobId)).thenReturn(Optional.of(job));
        when(fileStorageService.generateInternalDownloadUrl(eq(sourceFileId), any()))
                .thenReturn("http://host.docker.internal:9000/exam-files/DeToan.pdf?sig=x");
        when(aiServiceClient.enqueueOcrJob(any()))
                .thenThrow(new AiServiceNonRetryableException(ErrorCode.FORBIDDEN, "Preset is internal only", null));

        assertThatThrownBy(() -> handler.handle(event))
                .isInstanceOf(NonRetryableOutboxException.class)
                .hasMessageContaining("Preset is internal only");
    }

    @Test
    void onDeadLetter_marksQueuedOcrJobAsFailed() {
        UUID ocrJobId = UUID.randomUUID();
        OcrJob job = OcrJob.builder()
                .sourceFileId(UUID.randomUUID())
                .sourceFilename("DeToan.pdf")
                .serviceCode("ocr")
                .status(OcrJobStatus.QUEUED)
                .ownerId(UUID.randomUUID())
                .build();
        job.setId(ocrJobId);

        OutboxEvent event = OutboxEvent.builder()
                .aggregateType("OCR_JOB")
                .aggregateId(ocrJobId)
                .eventType(OutboxEventType.OCR_JOB_DISPATCH)
                .payload(Map.of())
                .status(OutboxEventStatus.DEAD)
                .build();
        event.setId(UUID.randomUUID());

        when(ocrJobRepository.findByIdAndDeletedAtIsNull(ocrJobId)).thenReturn(Optional.of(job));
        when(ocrJobRepository.save(any(OcrJob.class))).thenAnswer(inv -> inv.getArgument(0));

        handler.onDeadLetter(event, "Preset is internal only (HTTP 403)");

        assertThat(job.getStatus()).isEqualTo(OcrJobStatus.FAILED);
        assertThat(job.getErrorMessage()).isEqualTo("Preset is internal only (HTTP 403)");
        assertThat(job.getCompletedAt()).isNotNull();
    }
}
