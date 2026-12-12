package com.edu.exam.ocr.client.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;

/**
 * Payload gửi sang {@code POST /api/v1/services/ocr/jobs} hoặc {@code /run} của {@code ai-service}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AiServiceRunRequest(
        @JsonProperty("external_id") String externalId,
        @JsonProperty("config_code") String configCode,
        Map<String, Object> input,
        AiJobOverrides overrides
) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AiJobOverrides(
            String model,
            String thinking,
            Map<String, Object> config
    ) {
    }
}
