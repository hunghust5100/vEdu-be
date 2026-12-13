package com.edu.exam.questiongroup.dto;

import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import com.edu.exam.topic.dto.TopicBriefResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * DTO phản hồi rút gọn dùng cho tìm kiếm / bộ chọn nhóm câu hỏi trong ngân hàng.
 */
public record QuestionGroupSummaryResponse(
        UUID id,
        Long numericId,
        String label,
        String title,
        String plainTextPreview,
        int questionCount,
        BigDecimal defaultPoints,
        String subject,
        String grade,
        TopicBriefResponse topic,
        List<String> tags,
        QuestionGroupStatus status,
        ContentVisibility visibility,
        UUID ownerId,
        Instant createdAt,
        Instant updatedAt
) {
}
