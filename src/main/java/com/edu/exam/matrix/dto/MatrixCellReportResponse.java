package com.edu.exam.matrix.dto;

import com.edu.exam.matrix.entity.MatrixItemKind;
import com.edu.exam.question.entity.QuestionDifficulty;
import java.util.UUID;

/**
 * Báo cáo kết quả khớp và phân bổ ứng viên cho từng ô ma trận.
 */
public record MatrixCellReportResponse(
        int sectionIndex,
        int cellIndex,
        String label,
        MatrixItemKind itemKind,
        UUID topicId,
        String topicFullPath,
        boolean topicMissing,
        QuestionDifficulty difficulty,
        Integer difficultyLevel,
        int requestedCount,
        int availableCount,
        int allocatedCount,
        int shortageCount,
        int actualQuestionCount
) {
}
