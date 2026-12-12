package com.edu.exam.exam.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.UUID;

/**
 * Yêu cầu sắp xếp lại thứ tự các thành phần ({@code ExamSection}) trong đề thi.
 */
public record ReorderExamSectionsRequest(
        @NotEmpty(message = "Section IDs list must not be empty")
        List<UUID> sectionIds
) {
}
