package com.edu.exam.matrix.dto;

import com.edu.exam.exam.dto.ExamFullResponse;
import java.util.List;

/**
 * Kết quả sinh chính thức đề thi nháp ({@code DRAFT}) từ ma trận.
 */
public record GeneratedExamFromMatrixResponse(
        long seed,
        ExamFullResponse exam,
        List<MatrixCellReportResponse> cellReports,
        List<String> warnings
) {
}
