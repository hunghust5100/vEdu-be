package com.edu.exam.matrix.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.matrix.entity.ExamMatrixStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * DTO cập nhật mẫu ma trận đề thi (hỗ trợ chuyển {@code status} giữa {@code ACTIVE} và {@code ARCHIVED}).
 */
public record UpdateExamMatrixRequest(
        @NotBlank(message = "title is required")
        @Size(max = 300, message = "title must not exceed 300 characters")
        String title,

        @Size(max = 4000, message = "description must not exceed 4000 characters")
        String description,

        @Size(max = 100, message = "subject must not exceed 100 characters")
        String subject,

        @Size(max = 50, message = "grade must not exceed 50 characters")
        String grade,

        @Size(max = 100, message = "examType must not exceed 100 characters")
        String examType,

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

        ExamMatrixStatus status,

        ContentVisibility visibility
) {
}
