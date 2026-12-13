package com.edu.exam.questiongroup.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.model.SourceReference;
import com.edu.exam.questiongroup.entity.QuestionGroupStatus;
import com.edu.exam.topic.dto.TopicBriefResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * DTO phản hồi chi tiết đầy đủ một nhóm câu hỏi (kèm ngữ liệu và danh sách câu hỏi con đúng thứ tự).
 */
public record QuestionGroupResponse(
        UUID id,
        Long numericId,
        String label,
        String title,
        List<ContentBlock> introduction,
        BigDecimal defaultPoints,
        String subject,
        String grade,
        TopicBriefResponse topic,
        List<String> tags,
        QuestionGroupStatus status,
        ContentVisibility visibility,
        UUID ownerId,
        SourceReference sourceMeta,
        Long version,
        List<QuestionGroupItemResponse> questions,
        Instant createdAt,
        Instant updatedAt
) {
}
