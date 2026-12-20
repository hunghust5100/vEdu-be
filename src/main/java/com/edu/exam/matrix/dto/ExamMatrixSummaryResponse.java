package com.edu.exam.matrix.dto;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.matrix.entity.ExamMatrixStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * DTO phản hồi rút gọn dùng cho danh sách tìm kiếm mẫu ma trận đề thi.
 */
public record ExamMatrixSummaryResponse(
        UUID id,
        Long numericId,
        String title,
        String description,
        String subject,
        String grade,
        String examType,
        String schoolYear,
        Integer durationMinutes,
        BigDecimal totalPoints,
        int sectionCount,
        int expectedSingleQuestions,
        int expectedGroupCount,
        int expectedTotalQuestionsMin,
        Integer expectedTotalQuestionsMax,
        ExamMatrixStatus status,
        ContentVisibility visibility,
        UUID ownerId,
        Instant createdAt,
        Instant updatedAt
) {
}
