package com.edu.exam.matrix.dto;

import java.util.List;

/**
 * Kết quả kiểm tra độ khả dụng của ma trận (đã mô phỏng chống trùng chéo giữa các ô).
 */
public record MatrixAvailabilityResponse(
        boolean feasible,
        int totalRequestedItems,
        int totalAllocatedItems,
        int totalShortageItems,
        int estimatedTotalQuestions,
        List<String> warnings,
        List<MatrixCellReportResponse> cellReports
) {
}
