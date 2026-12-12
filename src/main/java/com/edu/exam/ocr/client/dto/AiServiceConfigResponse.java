package com.edu.exam.ocr.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;
import java.util.UUID;

/**
 * Cấu hình dịch vụ OCR trả về từ {@code GET /api/v1/services/ocr/configs} của {@code ai-service}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiServiceConfigResponse(
        UUID id,
        @JsonProperty("service_code") String serviceCode,
        String code,
        String name,
        @JsonProperty("pipeline_type") String pipelineType,
        String model,
        @JsonProperty("default_thinking") String defaultThinking,
        @JsonProperty("is_default") Boolean isDefault,
        @JsonProperty("is_active") Boolean isActive,
        Map<String, Object> config
) {
}
