package com.edu.exam.question.dto;

import com.edu.exam.content.model.ContentBlock;
import com.edu.exam.content.model.ContentVisibility;
import com.edu.exam.content.model.OcrFlags;
import com.edu.exam.content.model.SourceReference;
import com.edu.exam.question.entity.QuestionDifficulty;
import com.edu.exam.question.entity.QuestionStatus;
import com.edu.exam.question.entity.QuestionType;
import com.edu.exam.question.model.QuestionAnswer;
import com.edu.exam.question.model.QuestionPayload;
import com.edu.exam.topic.dto.TopicBriefResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * DTO phản hồi chi tiết đầy đủ của một câu hỏi (gồm cả UUID và ID số tăng dần {@code numericId}).
 */
public record QuestionResponse(
        UUID id,
        Long numericId,
        QuestionType type,
        List<ContentBlock> content,
        QuestionPayload payload,
        QuestionAnswer answer,
        List<ContentBlock> solution,
        BigDecimal defaultPoints,
        String subject,
        String grade,
        QuestionDifficulty difficulty,
        Integer difficultyLevel,
        String difficultyLabel,
        TopicBriefResponse topic,
        List<String> tags,
        QuestionStatus status,
        ContentVisibility visibility,
        UUID ownerId,
        SourceReference sourceMeta,
        OcrFlags ocrFlags,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
