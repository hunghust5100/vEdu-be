package com.edu.exam.questiongroup.dto;

import com.edu.exam.question.dto.CreateQuestionRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Đầu vào thêm câu hỏi con vào nhóm (hỗ trợ cả 2 chế độ: chọn {@code questionId} có sẵn từ ngân hàng
 * HOẶC nhập thủ công {@code newQuestion} để tạo mới và gắn vào nhóm trong cùng 1 transaction).
 */
public record GroupQuestionInput(
        UUID questionId,
        @Valid CreateQuestionRequest newQuestion,
        @DecimalMin(value = "0.0", message = "Points override must be >= 0")
        BigDecimal pointsOverride
) {
}
