package com.edu.exam.matrix.dto;

import java.util.List;

/**
 * Kết quả sinh thử đề thi từ ma trận kèm {@code seed} để tái lập chính xác khi chốt sinh đề.
 */
public record MatrixPreviewResponse(
        long seed,
        boolean feasible,
        int totalQuestions,
        List<String> warnings,
        List<MatrixCellReportResponse> cellReports,
        List<MatrixPreviewSectionResponse> sections
) {
}
