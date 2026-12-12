package com.edu.exam.questiongroup.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Yêu cầu sắp xếp lại thứ tự câu hỏi con và cập nhật điểm ghi đè trong nhóm câu hỏi.
 */
public record ReorderGroupQuestionsRequest(
        @NotEmpty(message = "Items list must not be empty")
        List<@Valid ItemOrder> items
) {
    public record ItemOrder(
            @NotNull(message = "Question ID is required")
            UUID questionId,
            @DecimalMin(value = "0.0", message = "Points override must be >= 0")
            BigDecimal pointsOverride
    ) {
    }
}
