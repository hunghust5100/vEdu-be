package com.edu.exam.content.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * Cờ cảnh báo chất lượng sau OCR/hậu kiểm (tương thích exam.schema.json của ai-service).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OcrFlags(
        Boolean needsReview,
        List<String> warnings,
        Double confidence
) {
}
