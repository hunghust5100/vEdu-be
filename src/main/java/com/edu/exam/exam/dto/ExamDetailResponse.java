package com.edu.exam.exam.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exam.entity.ExamStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * DTO thông tin tổng quan đề thi kèm danh sách tóm tắt các thành phần ({@code sections}).
 */
public record ExamDetailResponse(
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
        List<ContentBlock> instructions,
        List<ContentBlock> closing,
        UUID sourceFileId,
        Integer sourcePages,
        UUID sourceMatrixId,
        boolean hasAnswers,
        boolean hasSolutions,
        ExamStatus status,
        ContentVisibility visibility,
        UUID ownerId,
        Long version,
        List<ExamSectionSummaryResponse> sections,
        Instant createdAt,
        Instant updatedAt
) {
}
