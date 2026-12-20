package com.edu.exam.matrix.dto;

import com.edu.exam.matrix.entity.MatrixGroupDifficultyMode;
import com.edu.exam.matrix.entity.MatrixGroupMatchMode;
import com.edu.exam.matrix.entity.MatrixItemKind;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionType;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Định nghĩa một ô ràng buộc trong phần thi của ma trận đề thi.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MatrixCellDefinition(
        @NotNull(message = "itemKind is required")
        MatrixItemKind itemKind,

        @NotNull(message = "count is required")
        @Min(value = 1, message = "count must be at least 1")
        @Max(value = 500, message = "count must not exceed 500")
        Integer count,

        UUID topicId,

        Boolean includeSubTopics,

        Boolean inheritMatrixFilters,

        QuestionDifficulty difficulty,

        List<QuestionType> questionTypes,

        List<String> tags,

        Boolean requireAnswer,

        Boolean requireSolution,

        @Min(value = 1, message = "minGroupSize must be at least 1")
        Integer minGroupSize,

        @Min(value = 1, message = "maxGroupSize must be at least 1")
        Integer maxGroupSize,

        MatrixGroupMatchMode groupTypeMatchMode,

        MatrixGroupDifficultyMode groupDifficultyMatchMode,

        @DecimalMin(value = "0.00", message = "pointsPerItem must not be negative")
        BigDecimal pointsPerItem,

        @Size(max = 200, message = "label must not exceed 200 characters")
        String label
) {
    public boolean effectiveIncludeSubTopics() {
        return includeSubTopics == null || includeSubTopics;
    }

    public boolean effectiveInheritMatrixFilters() {
        return inheritMatrixFilters == null || inheritMatrixFilters;
    }

    public boolean effectiveRequireAnswer() {
        return Boolean.TRUE.equals(requireAnswer);
    }

    public boolean effectiveRequireSolution() {
        return Boolean.TRUE.equals(requireSolution);
    }

    public MatrixGroupMatchMode effectiveGroupTypeMatchMode() {
        return groupTypeMatchMode != null ? groupTypeMatchMode : MatrixGroupMatchMode.ALL_CHILDREN;
    }

    public MatrixGroupDifficultyMode effectiveGroupDifficultyMatchMode() {
        return groupDifficultyMatchMode != null
                ? groupDifficultyMatchMode
                : MatrixGroupDifficultyMode.AVERAGE_ROUNDED;
    }
}
