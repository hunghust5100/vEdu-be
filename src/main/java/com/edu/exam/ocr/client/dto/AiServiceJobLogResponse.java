package com.edu.exam.ocr.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Nhật ký bước xử lý trả về từ {@code GET /api/v1/jobs/{job_id}/logs} của {@code ai-service}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiServiceJobLogResponse(
        Long id,
        @JsonProperty("job_id") UUID jobId,
        String step,
        String status,
        Integer attempt,
        @JsonProperty("duration_ms") Integer durationMs,
        @JsonProperty("tokens_in") Integer tokensIn,
        @JsonProperty("tokens_out") Integer tokensOut,
        BigDecimal credits,
        @JsonProperty("cost_usd") BigDecimal costUsd,
        Map<String, Object> detail,
        @JsonProperty("created_at") Instant createdAt
) {
}
