package com.edu.exam.matrix.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * DTO một phần thi trong kết quả xem trước đề từ ma trận.
 */
public record MatrixPreviewSectionResponse(
        int orderIndex,
        String label,
        String title,
        BigDecimal points,
        List<MatrixPreviewItemResponse> items
) {
}
