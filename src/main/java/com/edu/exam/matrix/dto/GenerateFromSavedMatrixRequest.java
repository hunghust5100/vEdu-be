package com.edu.exam.matrix.dto;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.matrix.entity.MatrixShortagePolicy;
import com.edu.exam.matrix.entity.MatrixVisibilityScope;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * DTO sinh đề thi nháp ({@code DRAFT}) từ mẫu ma trận đã lưu kèm các tùy chọn ghi đè.
 */
public record GenerateFromSavedMatrixRequest(
        @Size(max = 300, message = "title must not exceed 300 characters")
        String title,

        @Size(max = 60, message = "examCode must not exceed 60 characters")
        String examCode,

        @Size(max = 50, message = "schoolYear must not exceed 50 characters")
        String schoolYear,

        @Min(value = 1, message = "durationMinutes must be at least 1")
        Integer durationMinutes,

        @DecimalMin(value = "0.00", message = "totalPoints must not be negative")
        BigDecimal totalPoints,

        Long seed,

        MatrixShortagePolicy shortagePolicy,

        MatrixVisibilityScope visibilityScope,

        List<UUID> excludeQuestionIds,

        List<UUID> excludeGroupIds,

        ContentVisibility visibility
) {
}
