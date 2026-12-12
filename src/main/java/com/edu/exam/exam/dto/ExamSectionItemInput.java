package com.edu.exam.exam.dto;

import com.edu.exam.question.dto.CreateQuestionRequest;
import com.edu.exam.questiongroup.dto.CreateQuestionGroupRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Đầu vào Dual-Mode cho một mục trong thành phần đề thi: hỗ trợ chọn từ ngân hàng hoặc tạo mới inline.
 */
public record ExamSectionItemInput(
        @NotNull(message = "Item source mode is required")
        ExamItemSourceMode mode,

        UUID questionId,

        @Valid
        CreateQuestionRequest newQuestion,

        UUID questionGroupId,

        @Valid
        CreateQuestionGroupRequest newQuestionGroup,

        @Size(max = 30, message = "Display number must not exceed 30 characters")
        String displayNumber,

        @Size(max = 120, message = "Display label must not exceed 120 characters")
        String displayLabel,

        @DecimalMin(value = "0.0", message = "Points override must be >= 0")
        BigDecimal pointsOverride
) {
}
