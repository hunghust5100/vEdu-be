package com.edu.exam.exam.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.exam.entity.ExamStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Cây đề thi đầy đủ (metadata, hướng dẫn đầu/cuối đề, toàn bộ thành phần, câu hỏi lẻ, nhóm câu hỏi và media URLs).
 */
public record ExamFullResponse(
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
        List<ExamSectionDetailResponse> sections,
        Instant createdAt,
        Instant updatedAt
) {
}
