package com.edu.exam.ocr.dto;

import com.edu.exam.ocr.entity.OcrJobStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * DTO tóm tắt tác vụ OCR dùng cho danh sách lịch sử và phân trang (không kéo theo {@code rawOutput} lớn).
 */
public record OcrJobSummaryResponse(
        UUID id,
        UUID aiJobId,
        UUID sourceFileId,
        String sourceFilename,
        String configCode,
        String pipelineType,
        String model,
        OcrJobStatus status,
        boolean autoImport,
        int schemaErrorCount,
        int inputTokens,
        int outputTokens,
        BigDecimal costUsd,
        Integer durationMs,
        String errorMessage,
        UUID importedExamId,
        Instant importedAt,
        UUID ownerId,
        Instant createdAt,
        Instant completedAt
) {
}
