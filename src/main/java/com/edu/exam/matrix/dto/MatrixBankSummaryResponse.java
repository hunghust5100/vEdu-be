package com.edu.exam.matrix.dto;

import com.edu.exam.question.entity.QuestionType;
import java.util.Map;

/**
 * Thống kê nhanh khả năng cung ứng của ngân hàng câu hỏi (tách biệt câu đơn và nhóm câu hợp lệ).
 */
public record MatrixBankSummaryResponse(
        long totalSingleQuestions,
        Map<Integer, Long> singleByDifficulty,
        long singleUnratedDifficulty,
        Map<QuestionType, Long> singleByType,
        long totalQuestionGroups,
        Map<Integer, Long> groupsByComputedDifficulty,
        long groupsUnratedDifficulty,
        Map<Integer, Long> groupsByChildCount,
        Map<QuestionType, Long> groupsByType
) {
}
