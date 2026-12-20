package com.edu.exam.course.dto;

import com.edu.exam.exam.entity.ExamStatus;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Thông tin tóm tắt đề thi gắn vào bài học (không bao giờ chứa {@code answer} hay {@code solution}).
 */
public record LessonExamBriefResponse(
        UUID examId,
        Long numericId,
        String title,
        String subject,
        String grade,
        Integer durationMinutes,
        int totalQuestions,
        BigDecimal totalPoints,
        ExamStatus status
) {
}
