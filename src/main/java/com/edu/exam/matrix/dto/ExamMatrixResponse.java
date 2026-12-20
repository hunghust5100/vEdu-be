package com.edu.exam.matrix.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.matrix.entity.ExamMatrixStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * DTO phản hồi đầy đủ mẫu ma trận đề thi.
 */
public record ExamMatrixResponse(
        UUID id,
        Long numericId,
        String title,
        String description,
        String subject,
        String grade,
        String examType,
        String schoolYear,
        String organization,
        String language,
        Integer durationMinutes,
        BigDecimal totalPoints,
        List<ContentBlock> instructions,
        List<ContentBlock> closing,
        List<ExamMatrixSectionResponse> sections,
        int expectedSingleQuestions,
        int expectedGroupCount,
        int expectedTotalQuestionsMin,
        Integer expectedTotalQuestionsMax,
        ExamMatrixStatus status,
        ContentVisibility visibility,
        UUID ownerId,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
