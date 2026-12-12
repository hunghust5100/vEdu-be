package com.edu.exam.exam.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Yêu cầu sắp xếp lại thứ tự item và cập nhật số hiệu/nhãn/điểm ghi đè trong một phần đề thi.
 */
public record ReorderExamSectionItemsRequest(
        @NotEmpty(message = "Items list must not be empty")
        List<@Valid ItemOrder> items
) {
    public record ItemOrder(
            @NotNull(message = "Item ID is required")
            UUID itemId,
            @Size(max = 30, message = "Display number must not exceed 30 characters")
            String displayNumber,
            @Size(max = 120, message = "Display label must not exceed 120 characters")
            String displayLabel,
            @DecimalMin(value = "0.0", message = "Points override must be >= 0")
            BigDecimal pointsOverride
    ) {
    }
}
