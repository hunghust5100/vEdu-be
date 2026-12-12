package com.edu.exam.exam.dto;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exam.entity.ExamStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * DTO tóm tắt đề thi dùng cho danh sách tìm kiếm và phân trang.
 */
public record ExamSummaryResponse(
        UUID id,
        Long numericId,
        String title,
        String subject,
        String grade,
        String examType,
        String examCode,
        String schoolYear,
        String organization,
        String language,
        Integer durationMinutes,
        BigDecimal totalPoints,
        int totalQuestions,
        int sectionCount,
        boolean hasAnswers,
        boolean hasSolutions,
        ExamStatus status,
        ContentVisibility visibility,
        UUID ownerId,
        Instant createdAt,
        Instant updatedAt
) {
}
