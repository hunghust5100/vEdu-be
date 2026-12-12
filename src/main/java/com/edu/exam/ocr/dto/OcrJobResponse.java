package com.edu.exam.ocr.dto;

import com.edu.exam.ocr.entity.OcrJobStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * DTO phản hồi chi tiết một tác vụ OCR kèm kết quả thô, thống kê chi phí và liên kết đề thi đã import.
 */
public record OcrJobResponse(
        UUID id,
        UUID aiJobId,
        UUID sourceFileId,
        String sourceFilename,
        String serviceCode,
        String configCode,
        String pipelineType,
        String model,
        OcrJobStatus status,
        boolean autoImport,
        Map<String, Object> rawOutput,
        List<String> schemaErrors,
        Map<String, Object> usageMeta,
        int inputTokens,
        int outputTokens,
        int cachedTokens,
        BigDecimal credits,
        BigDecimal costUsd,
        Integer durationMs,
        String errorMessage,
        UUID importedExamId,
        Instant importedAt,
        UUID ownerId,
        Instant createdAt,
        Instant updatedAt,
        Instant completedAt
) {
}
