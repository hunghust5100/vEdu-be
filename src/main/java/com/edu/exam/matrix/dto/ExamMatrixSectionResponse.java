package com.edu.exam.matrix.dto;

import com.edu.exam.content.model.ContentBlock;
import java.math.BigDecimal;
import java.util.List;

/**
 * DTO phản hồi chi tiết một phần thi trong mẫu ma trận đề thi.
 */
public record ExamMatrixSectionResponse(
        String label,
        String title,
        List<ContentBlock> introduction,
        BigDecimal points,
        boolean shuffleItems,
        boolean sortByDifficulty,
        boolean resetDisplayNumber,
        List<ExamMatrixCellResponse> cells
) {
}
