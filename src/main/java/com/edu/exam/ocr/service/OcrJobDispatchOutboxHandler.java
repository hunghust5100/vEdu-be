package com.edu.exam.ocr.service;

import com.edu.exam.config.AiServiceProperties;
import com.edu.exam.ocr.client.AiServiceClient;
import com.edu.exam.ocr.client.dto.AiServiceJobResponse;
import com.edu.exam.ocr.client.dto.AiServiceRunRequest;
import com.edu.exam.ocr.client.dto.AiServiceRunRequest.AiJobOverrides;
import com.edu.exam.ocr.entity.OcrJob;
import com.edu.exam.ocr.entity.OcrJobStatus;
import com.edu.exam.ocr.repository.OcrJobRepository;
import com.edu.exam.outbox.entity.OutboxEvent;
import com.edu.exam.outbox.entity.OutboxEventType;
import com.edu.exam.outbox.service.OutboxEventHandler;
import com.edu.exam.storage.service.FileStorageService;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Outbox handler gửi tác vụ OCR sang {@code ai-service} bất đồng bộ (ngoài transaction DB),
 * tự động sinh Presigned GET URL mới tại thời điểm gửi và kiểm tra idempotency theo {@code external_id} khi retry.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OcrJobDispatchOutboxHandler implements OutboxEventHandler {

    private final OcrJobRepository ocrJobRepository;
    private final AiServiceClient aiServiceClient;
    private final FileStorageService fileStorageService;
    private final AiServiceProperties aiServiceProperties;
    private final TransactionTemplate transactionTemplate;

    @Override
    public OutboxEventType supportedEventType() {
        return OutboxEventType.OCR_JOB_DISPATCH;
    }

    @Override
    public void handle(OutboxEvent event) {
        UUID ocrJobId = event.getAggregateId();
        OcrJob snapshot = transactionTemplate.execute(status ->
                ocrJobRepository.findByIdAndDeletedAtIsNull(ocrJobId).orElse(null)
        );
        if (snapshot == null) {
            log.info("Skipping OCR_JOB_DISPATCH outbox event {} because ocrJob {} no longer exists",
                    event.getId(), ocrJobId);
            return;
        }
        if (snapshot.getAiJobId() != null || snapshot.getStatus() == OcrJobStatus.SUCCEEDED) {
            log.debug("OCR job {} already dispatched (aiJobId={}); skipping duplicate outbox event {}",
                    ocrJobId, snapshot.getAiJobId(), event.getId());
            return;
        }

        // Kiểm tra idempotency trên ai-service ở các lần retry (tự động hoặc thủ công) để tránh gửi trùng gây tốn token LLM
        Map<String, Object> payload = event.getPayload() != null ? event.getPayload() : Map.of();
        AiServiceJobResponse aiResponse = null;
        if (event.getRetryCount() > 0 || Boolean.TRUE.equals(payload.get("_manualRetry"))) {
            Optional<AiServiceJobResponse> existingRemote = aiServiceClient.findJobByExternalId(
                    snapshot.getServiceCode(),
                    ocrJobId.toString()
            );
            if (existingRemote.isPresent()) {
                aiResponse = existingRemote.get();
                log.info("Idempotency hit on retry: adopted existing aiJobId={} for ocrJobId={}",
                        aiResponse.id(), ocrJobId);
            }
        }

        if (aiResponse == null) {
            String presignedFileUrl = fileStorageService.generateInternalDownloadUrl(
                    snapshot.getSourceFileId(),
                    Duration.ofSeconds(aiServiceProperties.getPresignedFileTtlSeconds())
            );

            Map<String, Object> aiInput = new LinkedHashMap<>();
            aiInput.put("file_url", presignedFileUrl);
            aiInput.put("filename", snapshot.getSourceFilename());
            aiInput.put("exam_id", ocrJobId.toString());

            AiJobOverrides overrides = buildOverrides(payload);
            AiServiceRunRequest aiRequest = new AiServiceRunRequest(
                    ocrJobId.toString(),
                    asString(payload.get("configCode")),
                    aiInput,
                    overrides
            );

            aiResponse = aiServiceClient.enqueueOcrJob(aiRequest);
        }

        AiServiceJobResponse finalResponse = aiResponse;
        transactionTemplate.executeWithoutResult(status -> ocrJobRepository.findByIdAndDeletedAtIsNull(ocrJobId)
                .ifPresent(job -> {
                    if (finalResponse.id() != null) {
                        job.setAiJobId(finalResponse.id());
                    }
                    if (finalResponse.pipelineType() != null) {
                        job.setPipelineType(finalResponse.pipelineType());
                    }
                    if (finalResponse.model() != null) {
                        job.setModel(finalResponse.model());
                    }
                    // Không ghi đè ngược nếu webhook đã hoàn tất job trước khi outbox kịp lưu aiJobId
                    if (job.getStatus() == OcrJobStatus.QUEUED) {
                        OcrJobStatus remoteStatus = OcrJobStatus.fromAiStatus(finalResponse.status());
                        job.setStatus(remoteStatus);
                        if (remoteStatus == OcrJobStatus.SUCCEEDED || remoteStatus == OcrJobStatus.FAILED) {
                            job.setCompletedAt(
                                    finalResponse.finishedAt() != null ? finalResponse.finishedAt() : Instant.now()
                            );
                        }
                    }
                    ocrJobRepository.save(job);
                }));
    }

    @SuppressWarnings("unchecked")
    private AiJobOverrides buildOverrides(Map<String, Object> payload) {
        String model = asString(payload.get("model"));
        String thinking = asString(payload.get("thinking"));
        Map<String, Object> extraConfig = payload.get("extraConfig") instanceof Map<?, ?> m && !m.isEmpty()
                ? (Map<String, Object>) m
                : null;
        if (model == null && thinking == null && extraConfig == null) {
            return null;
        }
        return new AiJobOverrides(model, thinking, extraConfig);
    }

    private String asString(Object obj) {
        if (obj instanceof String s) {
            String trimmed = s.trim();
            return trimmed.isEmpty() ? null : trimmed;
        }
        return null;
    }
}
