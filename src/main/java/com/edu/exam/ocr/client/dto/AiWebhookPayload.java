package com.edu.exam.ocr.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Payload callback Webhook gửi từ {@code ai-service} ({@code build_webhook_payload}) về {@code backend-service}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiWebhookPayload(
        String event,
        @JsonProperty("job_id") UUID jobId,
        @JsonProperty("external_id") String externalId,
        @JsonProperty("service_code") String serviceCode,
        @JsonProperty("pipeline_type") String pipelineType,
        String model,
        String status,
        Map<String, Object> output,
        String error,
        AiWebhookUsage usage,
        @JsonProperty("created_at") Instant createdAt,
        @JsonProperty("finished_at") Instant finishedAt
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AiWebhookUsage(
            @JsonProperty("input_tokens") Integer inputTokens,
            @JsonProperty("output_tokens") Integer outputTokens,
            @JsonProperty("cached_tokens") Integer cachedTokens,
            BigDecimal credits,
            @JsonProperty("cost_usd") BigDecimal costUsd,
            @JsonProperty("usage_meta") Map<String, Object> usageMeta,
            @JsonProperty("duration_ms") Integer durationMs
    ) {
    }
}
