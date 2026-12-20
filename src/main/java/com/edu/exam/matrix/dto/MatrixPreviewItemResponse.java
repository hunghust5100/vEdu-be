package com.edu.exam.matrix.dto;

import com.edu.exam.matrix.entity.MatrixItemKind;
import com.edu.exam.question.dto.QuestionSummaryResponse;
import java.math.BigDecimal;

/**
 * DTO một mục câu đơn hoặc nhóm câu hỏi trong kết quả xem trước ma trận.
 */
public record MatrixPreviewItemResponse(
        int orderIndex,
        MatrixItemKind itemKind,
        String displayNumber,
        String displayLabel,
        BigDecimal pointsOverride,
        QuestionSummaryResponse question,
        MatrixPreviewGroupResponse questionGroup
) {
}
