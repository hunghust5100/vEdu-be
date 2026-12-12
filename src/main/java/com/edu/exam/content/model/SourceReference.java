package com.edu.exam.content.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * Truy vết vị trí trang và hộp bao chuẩn hóa (0-1) trên tài liệu nguồn (tương thích exam.schema.json của ai-service).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SourceReference(
        List<Integer> pages,
        List<Double> bbox
) {
}
