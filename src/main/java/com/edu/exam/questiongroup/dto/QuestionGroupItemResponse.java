package com.edu.exam.questiongroup.dto;

import com.edu.exam.question.dto.QuestionResponse;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Một câu hỏi con bên trong chi tiết {@link QuestionGroupResponse} kèm thứ tự và điểm ghi đè.
 */
public record QuestionGroupItemResponse(
        UUID itemId,
        int orderIndex,
        BigDecimal pointsOverride,
        QuestionResponse question
) {
}
