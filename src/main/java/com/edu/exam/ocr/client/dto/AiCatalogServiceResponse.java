package com.edu.exam.ocr.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Thông tin dịch vụ AI công khai kèm danh sách tùy chọn từ {@code GET /api/v1/catalog/services/{service_code}}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AiCatalogServiceResponse(
        @JsonProperty("service_code") String serviceCode,
        String name,
        String description,
        @JsonProperty("supports_sync") Boolean supportsSync,
        @JsonProperty("supports_async") Boolean supportsAsync,
        @JsonProperty("input_modes") List<String> inputModes,
        @JsonProperty("default_option_code") String defaultOptionCode,
        List<AiCatalogOptionResponse> options
) {
    public static AiCatalogServiceResponse emptyOcrCatalog() {
        return new AiCatalogServiceResponse(
                "ocr",
                "Trích xuất đề thi (OCR)",
                "",
                true,
                true,
                List.of("file_url"),
                null,
                List.of()
        );
    }
}
