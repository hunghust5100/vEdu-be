package com.edu.exam.matrix.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.matrix.entity.MatrixShortagePolicy;
import com.edu.exam.matrix.entity.MatrixVisibilityScope;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * DTO sinh đề thi nháp ({@code DRAFT}) trực tiếp từ định nghĩa ma trận inline không cần lưu mẫu.
 */
public record GenerateFromInlineMatrixRequest(
        @NotBlank(message = "title is required")
        @Size(max = 300, message = "title must not exceed 300 characters")
        String title,

        @Size(max = 100, message = "subject must not exceed 100 characters")
        String subject,

        @Size(max = 50, message = "grade must not exceed 50 characters")
        String grade,

        @Size(max = 100, message = "examType must not exceed 100 characters")
        String examType,

        @Size(max = 60, message = "examCode must not exceed 60 characters")
        String examCode,

        @Size(max = 50, message = "schoolYear must not exceed 50 characters")
        String schoolYear,

        @Size(max = 255, message = "organization must not exceed 255 characters")
        String organization,

        @Size(max = 16, message = "language must not exceed 16 characters")
        String language,

        @Min(value = 1, message = "durationMinutes must be at least 1")
        Integer durationMinutes,

        @DecimalMin(value = "0.00", message = "totalPoints must not be negative")
        BigDecimal totalPoints,

        List<ContentBlock> instructions,

        List<ContentBlock> closing,

        @NotEmpty(message = "Matrix must contain at least one section")
        @Valid
        List<MatrixSectionDefinition> sections,

        Long seed,

        MatrixShortagePolicy shortagePolicy,

        MatrixVisibilityScope visibilityScope,

        List<UUID> excludeQuestionIds,

        List<UUID> excludeGroupIds,

        ContentVisibility visibility
) {
}
