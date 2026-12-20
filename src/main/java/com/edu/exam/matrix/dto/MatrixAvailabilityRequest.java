package com.edu.exam.matrix.dto;

import com.edu.exam.matrix.entity.MatrixVisibilityScope;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * DTO kiểm tra độ khả dụng hoặc xem trước cho định nghĩa ma trận inline.
 */
public record MatrixAvailabilityRequest(
        @Size(max = 100, message = "subject must not exceed 100 characters")
        String subject,

        @Size(max = 50, message = "grade must not exceed 50 characters")
        String grade,

        @NotEmpty(message = "Matrix must contain at least one section")
        @Valid
        List<MatrixSectionDefinition> sections,

        MatrixVisibilityScope visibilityScope,

        List<UUID> excludeQuestionIds,

        List<UUID> excludeGroupIds,

        Long seed
) {
}
