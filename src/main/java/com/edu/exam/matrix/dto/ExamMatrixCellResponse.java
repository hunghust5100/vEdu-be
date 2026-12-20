package com.edu.exam.matrix.dto;

import com.edu.exam.matrix.entity.MatrixGroupDifficultyMode;
import com.edu.exam.matrix.entity.MatrixGroupMatchMode;
import com.edu.exam.matrix.entity.MatrixItemKind;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.topic.dto.TopicBriefResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * DTO phản hồi chi tiết một ô ma trận kèm thông tin Topic đã làm giàu và cờ {@code topicMissing}.
 */
public record ExamMatrixCellResponse(
        MatrixItemKind itemKind,
        int count,
        UUID topicId,
        TopicBriefResponse topic,
        boolean topicMissing,
        boolean includeSubTopics,
        boolean inheritMatrixFilters,
        QuestionDifficulty difficulty,
        Integer difficultyLevel,
        List<QuestionType> questionTypes,
        List<String> tags,
        boolean requireAnswer,
        boolean requireSolution,
        Integer minGroupSize,
        Integer maxGroupSize,
        MatrixGroupMatchMode groupTypeMatchMode,
        MatrixGroupDifficultyMode groupDifficultyMatchMode,
        BigDecimal pointsPerItem,
        String label
) {
}
