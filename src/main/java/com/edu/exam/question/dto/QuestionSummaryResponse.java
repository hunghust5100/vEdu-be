package com.edu.exam.question.dto;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.topic.dto.TopicBriefResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * DTO phản hồi rút gọn dùng cho danh sách tìm kiếm / bộ chọn câu hỏi trong Ngân hàng Câu hỏi.
 */
public record QuestionSummaryResponse(
        UUID id,
        Long numericId,
        QuestionType type,
        String plainTextPreview,
        BigDecimal defaultPoints,
        String subject,
        String grade,
        QuestionDifficulty difficulty,
        Integer difficultyLevel,
        String difficultyLabel,
        TopicBriefResponse topic,
        List<String> tags,
        boolean hasAnswer,
        boolean hasSolution,
        QuestionStatus status,
        ContentVisibility visibility,
        UUID ownerId,
        Instant createdAt,
        Instant updatedAt
) {
}
