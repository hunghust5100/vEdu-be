package com.edu.exam.ocr.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Một tùy chọn (preset) công khai từ Client Service Catalog của {@code ai-service}
 * (không chứa thông tin kỹ thuật nội bộ như provider, model, pipeline_type hay config JSON).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiCatalogOptionResponse(
        String code,
        String name,
        String description,
        String tier,
        @JsonProperty("is_default") Boolean isDefault,
        @JsonProperty("display_order") Integer displayOrder
) {
}
