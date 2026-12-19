package com.edu.exam.ocr.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Phản hồi chuẩn của {@code ai-service} cho {@code /jobs}, {@code /run} và {@code GET /api/v1/jobs/{id}}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiServiceJobResponse(
        UUID id,
        @JsonProperty("external_id") String externalId,
        @JsonProperty("service_code") String serviceCode,
        @JsonProperty("pipeline_type") String pipelineType,
        String model,
        String status,
        Map<String, Object> output,
        @JsonProperty("input_tokens") Integer inputTokens,
        @JsonProperty("output_tokens") Integer outputTokens,
        @JsonProperty("cached_tokens") Integer cachedTokens,
        BigDecimal credits,
        @JsonProperty("cost_usd") BigDecimal costUsd,
        @JsonProperty("usage_meta") Map<String, Object> usageMeta,
        @JsonProperty("duration_ms") Integer durationMs,
        String error,
        @JsonProperty("webhook_status") String webhookStatus,
        @JsonProperty("created_at") Instant createdAt,
        @JsonProperty("started_at") Instant startedAt,
        @JsonProperty("finished_at") Instant finishedAt
) {
}
